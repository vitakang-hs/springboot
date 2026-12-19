package com.hyunsu.springboot.member.infrastructure;

import com.hyunsu.springboot.global.config.properties.MailSenderProperties;
import com.hyunsu.springboot.global.exception.CustomException;
import com.hyunsu.springboot.global.exception.ErrorCode;
import com.hyunsu.springboot.member.infrastructure.mail.SmtpEmailSender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SmtpEmailSenderTest {

    @Mock JavaMailSender javaMailSender;

    private SmtpEmailSender sender() {
        return new SmtpEmailSender(javaMailSender, new MailSenderProperties("from@example.com", "서비스"));
    }

    @Test
    @DisplayName("받는 사람에게 인증코드가 담긴 메일을 보낸다")
    void send() {
        sender().sendVerificationCode("user@example.com", "123456");

        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("user@example.com");
        assertThat(mail.getValue().getFrom()).isEqualTo("from@example.com");
        assertThat(mail.getValue().getSubject()).contains("서비스");
        assertThat(mail.getValue().getText()).contains("123456");
    }

    @Test
    @DisplayName("메일 서버 오류는 안내 가능한 예외로 바꾼다")
    void failure() {
        doThrow(new MailSendException("down")).when(javaMailSender).send(any(SimpleMailMessage.class));
        SmtpEmailSender sender = sender();

        assertThatThrownBy(() -> sender.sendVerificationCode("user@example.com", "123456"))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_SEND_FAILED);
    }
}
