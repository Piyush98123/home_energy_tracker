package com.device.device_service;

import com.device.device_service.entity.DeviceType;
import com.device.device_service.repository.DeviceRepository;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Slf4j
class DeviceServiceApplicationTests {

	@Autowired
	private DeviceRepository deviceRepository;

	private static final int DEVICE_COUNT = 200;
	public static final int USERS = 10;

	@Test
	void contextLoads() {
	}

	@Test
	void createDevices(){

		for (int i = 1; i <= DEVICE_COUNT; i++) {
			var device = new com.device.device_service.entity.Device();
			device.setName("Device " + i);
			device.setDeviceType(DeviceType.values()[i%DeviceType.values().length]);
			device.setLocation("Location " + ((i % 3)+1));
			device.setUserId((long) ((i % USERS)+1));
			deviceRepository.save(device);
		}
		log.info("Created {} devices", DEVICE_COUNT);
	}

}
