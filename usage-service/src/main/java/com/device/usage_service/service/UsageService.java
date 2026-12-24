package com.device.usage_service.service;

import com.device.usage_service.client.DeviceClient;
import com.device.usage_service.client.UserClient;
import com.device.usage_service.kafka.event.AlertingEvent;
import com.device.usage_service.kafka.event.EnergyUsageEvent;
import com.device.usage_service.modal.Device;
import com.device.usage_service.modal.DeviceDto;
import com.device.usage_service.modal.DeviceEnergy;
import com.device.usage_service.modal.UsageDto;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.QueryApi;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class UsageService {


    private final InfluxDBClient influxDBClient;

    private DeviceClient deviceClient;

    private UserClient userClient;

    private KafkaTemplate<String, AlertingEvent> kafkaTemplate;


    @Value("${influx.bucket}")
    private String influxBucket;

    @Value("${influx.org}")
    private String influxOrg;

    public UsageService(InfluxDBClient influxDBClient, DeviceClient deviceClient, UserClient userClient, KafkaTemplate<String, AlertingEvent> kafkaTemplate) {
        this.influxDBClient = influxDBClient;
        this.deviceClient = deviceClient;
        this.userClient = userClient;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = "energy-usage-topic", groupId = "usage-service")
    public void consumeEnergyUsageEvent(EnergyUsageEvent message) {
        log.info("Received energy usage event: {}", message);
        // Here you can add logic to process the energy usage event,
        // e.g., save it to a database
        try {
            Point point = Point.measurement("energy_usage")
                    .addTag("deviceId", String.valueOf(message.deviceId()))
                    .addField("energyConsumed", message.energyUsage())
                    .time(message.timestamp(), WritePrecision.MS);

            influxDBClient.getWriteApiBlocking().writePoint(influxBucket, influxOrg, point);
        } catch (Exception e) {
            log.error("Error while writing to InfluxDB: {}", e.getMessage());
        }

    }

    @Scheduled(cron = "*/10 * * * * *")
    public void scheduledTask() {
        log.info("Scheduled task executed");
        // Here you can add logic to perform a scheduled task,
        final Instant now = Instant.now();
        final Instant oneHourAgo = now.minusSeconds(3600);

        String fluxQuery = String.format("""
                from(bucket: "%s")
                  |> range(start: time(v: "%s"), stop: time(v: "%s"))
                  |> filter(fn: (r) => r["_measurement"] == "energy_usage")
                  |> filter(fn: (r) => r["_field"] == "energyConsumed")
                  |> group(columns: ["deviceId"])
                  |> sum(column: "_value")
                """, influxBucket, oneHourAgo.toString(), now);

        QueryApi queryApi = influxDBClient.getQueryApi();
        List<FluxTable> tables = queryApi.query(fluxQuery, influxOrg);
        List<DeviceEnergy> deviceEnergies = new ArrayList<>();
        for (FluxTable table : tables) {
            table.getRecords().forEach(record -> {
                Long deviceId = Long.parseLong(record.getValueByKey("deviceId").toString());
                double energyConsumed = (double) record.getValue();
                deviceEnergies.add(new DeviceEnergy(deviceId, energyConsumed, null));
            });
        }
        log.info("Device energies in the last hour: {}", deviceEnergies);
        for (DeviceEnergy deviceEnergy : deviceEnergies) {
            try {
                var deviceDto = deviceClient.getDeviceById(deviceEnergy.getDeviceId());
                if (deviceDto == null) {
                    log.warn("Device info not found for deviceId {}", deviceEnergy.getDeviceId());
                    continue;
                } else {
                    deviceEnergy.setUserId(deviceDto.userId());
                }
            } catch (Exception e) {
                log.error("Error while fetching device info for deviceId {}: {}", deviceEnergy.getDeviceId(), e.getMessage());
            }
        }
        // remove device energies with null userId
        deviceEnergies.removeIf(deviceEnergy -> deviceEnergy.getUserId() == null);

        // get user energy consumption by grouping device energies by userId
        Map<Long, List<DeviceEnergy>> userEnergyConsumption = deviceEnergies.stream()
                .collect(Collectors.groupingBy(DeviceEnergy::getUserId));

        log.info("User device energy consumption in the last hour: {}", userEnergyConsumption);

        List<Long> userIds = new ArrayList<>(userEnergyConsumption.keySet());
        final Map<Long, Double> userThresholds = new HashMap<>();
        final Map<Long, String> userEmailMap = new HashMap<>();

        for (Long userId : userIds) {
            try {
                var userDto = userClient.getUserById(userId);
                if (userDto == null) {
                    log.warn("User info not found for userId {}", userId);
                    continue;
                } else {
                    userThresholds.put(userId, userDto.energyAlertThreshold());
                    userEmailMap.put(userId, userDto.email());
                }
            } catch (Exception e) {
                log.error("Error while fetching user info for userId {}: {}", userId, e.getMessage());
            }
        }

        // check threadsholds against aggregated energy consumption
        List<Long> alertUsers = new ArrayList<>(userThresholds.keySet());
        for (Long userId : alertUsers) {
            double totalEnergyConsumed = Double.parseDouble(String.format("%.2f", userEnergyConsumption.get(userId).stream()
                    .mapToDouble(DeviceEnergy::getEnergyConsume)
                    .sum()));
            double threshold = Double.parseDouble(String.format("%.2f", userThresholds.get(userId)));
            if (totalEnergyConsumed > threshold) {
                log.warn("User {} has exceeded energy consumption threshold. Total consumed: {}, Threshold: {}", userId, totalEnergyConsumed, threshold);
                // Here you can add logic to send an alert to the user, e.g., via email
                String userEmail = userEmailMap.get(userId);
                log.info("Sending alert to user {} at email {}", userId, userEmail);
                AlertingEvent alertingEvent = AlertingEvent.builder().
                        email(userEmail).energyConsumed(totalEnergyConsumed).
                        threshold(threshold).userId(userId).message("You have exceeded your energy consumption threshold.").
                        build();

                // send this to the kafka topic
                kafkaTemplate.send("energy-alerts", alertingEvent);
            }

        }
    }

    public UsageDto getXDaysUsageForUser(Long userId, int days) {
        log.info("Getting usage for userId {} over past {} days", userId, days);
        List<DeviceDto> devicesDto = new ArrayList<>();
        try{
             devicesDto = deviceClient.getAllDevicesForUser(userId);
        }
        catch (RestClientException ex){
            log.error("Rest client exception occur {}",ex.getMessage());
        }

        final List<Device> devices = new ArrayList<>();
        for (DeviceDto deviceDto : devicesDto) {
            devices.add(Device.builder()
                    .id(deviceDto.id())
                    .name(deviceDto.name())
                    .type(deviceDto.type())
                    .location(deviceDto.location())
                    .userId(deviceDto.userId())
                    .build());
        }

        if (devices == null || devices.isEmpty()) {
            return UsageDto.builder()
                    .userId(userId)
                    .devices(null)
                    .build();
        }

        // build a set of device ids to filter on Flux query
        List<String> deviceIdStrings = devices.stream()
                .map(Device::getId)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();

        final Instant now = Instant.now();
        final Instant start  = now.minusSeconds((long) days * 24 * 3600);

        // build device filter "r[\"deviceId\"] == \"1\" or r[\"deviceId\"] == \"2\""
        final String deviceFilter = deviceIdStrings.stream()
                .map(idStr -> String.format("r[\"deviceId\"] == \"%s\"", idStr))
                .collect(Collectors.joining(" or "));

        String fluxQuery = String.format("""
        from(bucket: "%s")
          |> range(start: time(v: "%s"), stop: time(v: "%s"))
          |> filter(fn: (r) => r["_measurement"] == "energy_usage")
          |> filter(fn: (r) => r["_field"] == "energyConsumed")
          |> filter(fn: (r) => %s)
          |> group(columns: ["deviceId"])
          |> sum(column: "_value")
        """, influxBucket, start.toString(), now.toString(), deviceFilter);

        final Map<Long, Double> aggregatedMap = new HashMap<>();

        try {
            QueryApi queryApi = influxDBClient.getQueryApi();
            List<FluxTable> tables = queryApi.query(fluxQuery, influxOrg);

            for (FluxTable table : tables) {
                for (FluxRecord record : table.getRecords()) {
                    Object deviceIdObj = record.getValueByKey("deviceId");
                    String deviceIdStr = deviceIdObj == null ? null : deviceIdObj.toString();
                    if (deviceIdStr == null) continue;

                    Double energyConsumed = record.getValueByKey("_value") instanceof Number
                            ? ((Number) record.getValueByKey("_value")).doubleValue()
                            : 0.0;

                    try {
                        Long deviceId = Long.valueOf(deviceIdStr);
                        aggregatedMap.put(deviceId, aggregatedMap.getOrDefault(deviceId, 0.0) + energyConsumed);
                    } catch (NumberFormatException nfe) {
                        log.warn("Failed to parse deviceId from flux record: {}", deviceIdStr);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to query InfluxDB for user {} usage over {} days: {}", userId, days, e.getMessage());
            // set aggregatedConsumption to 0.0 on error
            devices.forEach(d -> d.setEnergyConsumed(0.0));
            return UsageDto.builder()
                    .userId(userId)
                    .devices(null)
                    .build();
        }

        // populate aggregated energy consumed per device
        for (Device device : devices) {
            if (device == null || device.getId() == null) continue;
            device.setEnergyConsumed(aggregatedMap.getOrDefault(device.getId(), 0.0));
        }

        log.info("Aggregated energy consumption for userId {}: {}", userId, aggregatedMap);

        final List<DeviceDto> resultDevices = devices.stream()
                .map(d -> DeviceDto.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .type(d.getType())
                        .location(d.getLocation())
                        .userId(d.getUserId())
                        .energyConsumed(d.getEnergyConsumed())
                        .build())
                .toList();

        return UsageDto.builder()
                .userId(userId)
                .devices(resultDevices)
                .build();

    }

}
