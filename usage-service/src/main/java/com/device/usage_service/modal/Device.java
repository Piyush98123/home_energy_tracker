package com.device.usage_service.modal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Device {

    Long id;
    String name;
    DeviceType type;
    String location;
    Long userId;
    Double energyConsumed;
}
