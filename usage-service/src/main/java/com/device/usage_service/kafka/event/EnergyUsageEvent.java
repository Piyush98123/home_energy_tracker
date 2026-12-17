package com.device.usage_service.kafka.event;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

public record EnergyUsageEvent(
        Long deviceId,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant timestamp, double energyUsage) {
}

