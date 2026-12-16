package com.device.device_service.dto;

import com.device.device_service.entity.DeviceType;
public record DeviceDto(Long id, String name, DeviceType type,
                        String location, Long userId) {
}
