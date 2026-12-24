package com.device.usage_service.modal;

import lombok.Builder;

@Builder
public record DeviceDto(Long id, String name, DeviceType type,
                        String location, Long userId, Double energyConsumed) {
}