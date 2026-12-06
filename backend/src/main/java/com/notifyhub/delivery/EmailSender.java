package com.notifyhub.delivery;

import com.notifyhub.config.NotifyHubProperties;
import com.notifyhub.notification.Channel;
import com.notifyhub.notification.Notification;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@Profile("worker")
public class EmailSender implements ChannelSender {

    private final JavaMailSender mailSender;
    private final NotifyHubProperties properties;

    public EmailSender(JavaMailSender mailSender, NotifyHubProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public void send(Notification notification, RenderedMessage message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.mailFrom());
        mail.setTo(notification.getRecipient());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        try {
            mailSender.send(mail);
        } catch (MailException e) {
            throw new DeliveryException("Email delivery failed: " + e.getMessage(), e);
        }
    }
}
