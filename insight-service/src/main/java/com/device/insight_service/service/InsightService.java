package com.device.insight_service.service;

import com.device.insight_service.client.UsageClient;
import com.device.insight_service.dto.DeviceDto;
import com.device.insight_service.dto.InsightDto;
import com.device.insight_service.dto.UsageDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class InsightService {

    private UsageClient usageClient;

    private ChatClient chatClient;

    public InsightService(UsageClient usageClient, ChatClient chatClient){
        this.usageClient=usageClient;
        this.chatClient=chatClient;
    }

    public InsightDto getSavingTips(Long userId) {
            UsageDto usageData = usageClient.getXdaysUsageForUser(userId, 4);
            double totalUsage = usageData.devices().stream().mapToDouble(DeviceDto::energyConsumed).sum();

            log.info("Calling ollama for userId {} and with total usage {}", userId, totalUsage);

            String prompt = new StringBuilder()
                    .append("This is my total consumption over the past 4 days.")
                    .append("How can I reduce my energy consumption?")
                    .append("Total energy used: \n")
                    .append(totalUsage)
                    .toString();

            ChatResponse chatResponse = getChatResponse(prompt);
            return InsightDto.builder().energyUsage(totalUsage).userId(userId).
                    savingTips(chatResponse.getResult().getOutput().getText()).build();
    }

    public InsightDto getOverview(Long userId) {

        UsageDto usageData = usageClient.getXdaysUsageForUser(userId, 4);

        double totalUsage = usageData.devices().stream().mapToDouble(DeviceDto::energyConsumed).sum();

        log.info("Calling ollama for userId {} and with total usage {}", userId, totalUsage);

        String prompt = new StringBuilder()
                .append("This is my total consumption over the past 4 days.")
                .append("How can I reduce my energy consumption? How does it compare to average households?")
                .append("Total energu used: \n")
                .append(totalUsage)
                .toString();

        ChatResponse chatResponse = getChatResponse(prompt);
        return InsightDto.builder().energyUsage(totalUsage).userId(userId).
                savingTips(chatResponse.getResult().getOutput().getText()).build();
    }

    private ChatResponse getChatResponse(String prompt) {
        return chatClient.prompt(Prompt.builder().content(prompt).build()).call().chatResponse();
    }
}
