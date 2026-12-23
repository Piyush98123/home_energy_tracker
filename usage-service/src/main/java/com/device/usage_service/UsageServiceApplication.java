package com.device.usage_service;

import com.device.usage_service.client.DeviceClient;
import com.device.usage_service.client.UserClient;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.service.registry.ImportHttpServices;

@SpringBootApplication
@ImportHttpServices(
		group = "device",
		types = DeviceClient.class
)

@ImportHttpServices(
		group = "user",
		types = UserClient.class
)
@EnableScheduling
public class UsageServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(UsageServiceApplication.class, args);
	}

}
