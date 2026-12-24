package com.luxferre.chroniqo.config;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.InputStream;
import java.util.Properties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessagePreparator;

/**
 * Test configuration that replaces the auto-configured {@link JavaMailSender}
 * with a no-op stub.
 *
 * <p>The test profile does not override {@code spring.mail.host}, so the
 * auto-configured sender would keep the production default and every
 * {@code @SpringBootTest} that triggers an email would open a real connection
 * to the external SMTP host. The stub accepts and discards every message
 * instead: email flows run without network access and without error noise,
 * while the production wiring stays untouched.
 *
 * <p>Because the auto-configuration backs off, {@link MailProperties} is
 * registered here explicitly — {@link com.luxferre.chroniqo.service.EmailService}
 * injects it for the sender address.
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
class TestMailConfig {

    @Bean
    JavaMailSender stubJavaMailSender() {
        return new NoopJavaMailSender();
    }

    private static MimeMessage newMimeMessage() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }

    private static final class NoopJavaMailSender implements JavaMailSender {

        @Override
        public MimeMessage createMimeMessage() {
            return newMimeMessage();
        }

        @Override
        public MimeMessage createMimeMessage(InputStream contentStream) throws MailException {
            return newMimeMessage();
        }

        @Override
        public void send(SimpleMailMessage simpleMessage) throws MailException {
            // no-op
        }

        @Override
        public void send(SimpleMailMessage... simpleMessages) throws MailException {
            // no-op
        }

        @Override
        public void send(MimeMessage mimeMessage) throws MailException {
            // no-op
        }

        @Override
        public void send(MimeMessage... mimeMessages) throws MailException {
            // no-op
        }

        @Override
        public void send(MimeMessagePreparator mimeMessagePreparator) throws MailException {
            // no-op
        }

        @Override
        public void send(MimeMessagePreparator... mimeMessagePreparators) throws MailException {
            // no-op
        }
    }
}
