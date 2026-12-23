package com.device.alert_service.service;

import com.device.alert_service.AlertRepository;
import com.device.alert_service.alert.Alert;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@Slf4j
public class EmailService {

    private final JavaMailSender javaMailSender;

    private final AlertRepository alertRepository;


    public EmailService(JavaMailSender javaMailSender, AlertRepository alertRepository) {
        this.javaMailSender = javaMailSender;
        this.alertRepository = alertRepository;
    }

    public void sendEmail(String to, String subject, String message, Long userId){
        log.info("Sending mail to {} subject {}",to, subject);
        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setTo(to);
        simpleMailMessage.setSubject(subject);
        simpleMailMessage.setText(message);
        simpleMailMessage.setFrom("noreply@salaryjugaad.com");

        Alert alert = Alert.builder()
                .userId(userId).createdAt(LocalDateTime.now())
                .build();

        try{
            javaMailSender.send(simpleMailMessage);
            alert.setSent(true);
        }
        catch (MailException e){
            alert.setSent(false);
            log.error("Error sending mail to userId {} email {} subject {} message {} error {}", userId, to, subject, message, e.getMessage());
        }
        finally {
            log.info("Saving alert to database for userId {} email {} subject {} message {} sent {}", userId, to, subject, message, alert.isSent());
            alertRepository.save(alert);
        }
        log.info("email sent to {}",to);
    }
}
