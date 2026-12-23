package com.device.alert_service.service;

import com.device.alert_service.kafka.event.AlertingEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AlertService {

    final EmailService emailService;

    public AlertService(EmailService emailService) {
        this.emailService = emailService;
    }


    @KafkaListener(topics = "energy-alerts", groupId = "alert-service")
    public void energyUsageEvents(AlertingEvent alertingEvent) {
        log.info("Received alert message: {}", alertingEvent);
        // Here you can add logic to send an email or push notification
        String subject="Energy Usage Alert For User "+alertingEvent.userId();
        final String message="Alert: "+alertingEvent.message()+"\n Threshold: "+ String.format("%.2f", alertingEvent.threshold())+
                "\n Energy Consumed: "+String.format("%.2f", alertingEvent.energyConsumed());

        emailService.sendEmail(alertingEvent.email(), subject, message, alertingEvent.userId());

    }
}
