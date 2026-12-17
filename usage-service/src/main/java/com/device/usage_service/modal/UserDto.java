package com.device.usage_service.modal;

import lombok.Builder;

@Builder
public record UserDto( Long id, String name, String surname, String email,
                       String address, boolean alerting, double energyAlertThreshold) {
}
