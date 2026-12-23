package com.device.alert_service.kafka.event;


import lombok.Builder;
import lombok.extern.jackson.Jacksonized;

@Builder
@Jacksonized
public record AlertingEvent(Long userId, String message,
                            double threshold, double energyConsumed, String email) {
}
