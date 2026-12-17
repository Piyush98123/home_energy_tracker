package com.device.usage_service.client;

import com.device.usage_service.modal.UserDto;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;

public interface UserClient {

    @GetExchange("/api/v1/user/{id}")
    UserDto getUserById(@PathVariable("id") Long id);
}
