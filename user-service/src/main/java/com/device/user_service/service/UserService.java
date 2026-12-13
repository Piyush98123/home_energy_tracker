package com.device.user_service.service;

import com.device.user_service.dto.UserDto;
import com.device.user_service.entity.User;
import com.device.user_service.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserDto createUser(UserDto userDto) {
        log.info("Creating user: {}", userDto);
        final User createdUser = User.builder().name(userDto.getName())
                .email(userDto.getEmail()).address(userDto.getAddress())
                .surname(userDto.getSurname()).alerting(userDto.isAlerting())
                .energyAlertingThreshold(userDto.getEnergyAlertThreshold())
                .build();
        User savedUser = userRepository.save(createdUser);
        return toDto(savedUser);
    }

    private UserDto toDto(User savedUser) {
        return UserDto.builder().id(savedUser.getId())
                .name(savedUser.getName()).email(savedUser.getEmail())
                .address(savedUser.getAddress()).surname(savedUser.getSurname())
                .alerting(savedUser.isAlerting())
                .energyAlertThreshold(savedUser.getEnergyAlertingThreshold())
                .build();
    }

    public UserDto getUserById(Long id) {
        log.info("Fetching user with id: {}", id);
        return userRepository.findById(id)
                .map(this::toDto)
                .orElse(null);
    }

    public void updateUser(Long id, UserDto userDto) {
        log.info("Updating user with id: {}", id);
        User existingUser = userRepository.findById(id).
                orElseThrow(()-> new RuntimeException("User not found with id: " + id));

        existingUser.setName(userDto.getName());
        existingUser.setSurname(userDto.getSurname());
        existingUser.setEmail(userDto.getEmail());
        existingUser.setAddress(userDto.getAddress());
        existingUser.setAlerting(userDto.isAlerting());
        existingUser.setEnergyAlertingThreshold(userDto.getEnergyAlertThreshold());

        userRepository.save(existingUser);
    }

    public void deleteUser(Long id) {
        log.info("Deleting user with id: {}", id);
        User existingUser = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));
        userRepository.delete(existingUser);
    }
}
