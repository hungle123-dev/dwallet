package com.dwallet.notification.infrastructure.adapter.email;

import com.dwallet.common.time.VietnamDays;
import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.domain.model.Template;
import com.dwallet.notification.application.domain.model.Transfer;
import com.dwallet.notification.application.exception.EmailNotSentException;
import com.dwallet.notification.application.port.EmailPort;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Component
public class EmailSender implements EmailPort {

    private static final Locale VIETNAMESE = Locale.of("vi", "VN");

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(VietnamDays.ZONE);

    private final JavaMailSender mailSender;

    private final TemplateEngine templateEngine;

    private final String from;

    public EmailSender(JavaMailSender mailSender, TemplateEngine templateEngine,
                       @Value("${dwallet.mail.from}") String from) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.from = from;
    }

    @Override
    public void send(Notification notification, Transfer transfer) {
        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(notification.recipient());
            helper.setSubject(subject(notification.template()));
            helper.setText(render(notification.template(), transfer), true);
            mailSender.send(message);
        } catch (MessagingException | MailException e) {
            throw new EmailNotSentException(notification, e);
        }
    }

    private String subject(Template template) {
        return switch (template) {
            case TRANSFER_SENT -> "Chuyển tiền thành công";
            case TRANSFER_RECEIVED -> "Bạn vừa nhận được tiền";
            case TRANSFER_FAILED -> "Chuyển tiền không thành công";
        };
    }

    //TRANSFER_SENT dùng templates/transfer-sent.html
    private String render(Template template, Transfer transfer) {
        var context = new Context(VIETNAMESE);
        context.setVariable("transfer", transfer);
        context.setVariable("amount", String.format(VIETNAMESE, "%,d ₫", transfer.getAmount()));
        context.setVariable("completedAt", format(transfer.getCompletedAt()));
        context.setVariable("reason", reason(transfer.getFailureCode()));
        return templateEngine.process(template.name().toLowerCase(Locale.ROOT).replace('_', '-'), context);
    }

    private String format(Instant time) {
        return time == null ? null : TIME.format(time);
    }

    private String reason(String failureCode) {
        return switch (failureCode) {
            case "INSUFFICIENT_FUNDS" -> "Số dư không đủ";
            case "WALLET_LOCKED" -> "Ví của một trong hai bên đang bị khóa";
            case null, default -> "Hệ thống không thực hiện được giao dịch";
        };
    }

}
