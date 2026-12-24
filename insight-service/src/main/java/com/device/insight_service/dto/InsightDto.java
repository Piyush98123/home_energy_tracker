package com.device.insight_service.dto;

import lombok.Builder;

@Builder
public record InsightDto(Long userId, String savingTips, double energyUsage) {
}
