package com.device.user_service;

import com.device.user_service.entity.User;
import com.device.user_service.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Slf4j
class UserServiceApplicationTests {

	public static final int USERS_COUNT = 10;
	@Autowired
	private UserRepository userRepository;



	@Test
	void contextLoads() {
	}

	@Test
	void createUsers(){
		for (int i = 1; i <= USERS_COUNT; i++) {
			User user = User.builder()
					.name("User" + i)
					.surname("Surname" + i)
					.email("user" + i + "@example.com")
					.address(i + " Example St")
					.alerting(i % 2 == 0)
					.energyAlertingThreshold(1000.0 + i)
					.build();
			userRepository.save(user);
		}
		log.info("User Repository populated successfully");
	}

}
