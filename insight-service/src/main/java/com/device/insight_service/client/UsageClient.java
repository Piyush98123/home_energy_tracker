package com.device.insight_service.client;

import com.device.insight_service.dto.UsageDto;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

public interface UsageClient {

    @GetExchange("/api/v1/usage/{userId}")
    public UsageDto getXdaysUsageForUser(@PathVariable("userId") Long userId, @RequestParam("days") int days);
}
