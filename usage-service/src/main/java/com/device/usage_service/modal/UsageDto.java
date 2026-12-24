package com.device.usage_service.modal;

import lombok.Builder;

import java.util.List;

@Builder
public record UsageDto(Long userId, List<DeviceDto> devices) {
}
