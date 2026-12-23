package com.device.usage_service.client;

import com.device.usage_service.modal.DeviceDto;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;

public interface DeviceClient {

    @GetExchange("/api/v1/device/{id}")
    DeviceDto getDeviceById(@PathVariable("id") Long Id);
}
