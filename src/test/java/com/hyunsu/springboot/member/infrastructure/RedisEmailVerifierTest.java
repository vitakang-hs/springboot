package com.hyunsu.springboot.member.infrastructure;

import com.hyunsu.springboot.member.infrastructure.redis.RedisEmailVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisEmailVerifierTest {

    private static final String EMAIL = "user@example.com";
    private static final String CODE_KEY = "email-verification-code:" + EMAIL;
    private static final String COOLDOWN_KEY = "email-verification-cooldown:" + EMAIL;
    private static final String ATTEMPTS_KEY = "email-verification-attempts:" + EMAIL;

    @Mock RedisTemplate<String, String> redisTemplate;
    @Mock ValueOperations<String, String> values;
    RedisEmailVerifier verifier;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(values);
        verifier = new RedisEmailVerifier(redisTemplate);
    }

    @Test
    @DisplayName("6자리 코드를 3분 동안 저장하고, 이전 실패 횟수를 지운다")
    void issueCode() {
        when(values.setIfAbsent(COOLDOWN_KEY, "1", Duration.ofMinutes(1))).thenReturn(true);

        String code = verifier.issueCode(EMAIL).orElseThrow();

        assertThat(code).matches("\\d{6}");
        verify(values).set(CODE_KEY, code, Duration.ofMinutes(3));
        verify(redisTemplate).delete(ATTEMPTS_KEY);
    }

    @Test
    @DisplayName("1분 안에 다시 요청하면 새 코드를 만들지 않는다")
    void issueCode_cooldown() {
        when(values.setIfAbsent(COOLDOWN_KEY, "1", Duration.ofMinutes(1))).thenReturn(false);

        assertThat(verifier.issueCode(EMAIL)).isEmpty();
        verify(values, never()).set(any(), any(), any(Duration.class));
    }

    @Test
    @DisplayName("맞는 코드는 한 번 쓰면 폐기된다")
    void verifyCode_success() {
        when(values.get(CODE_KEY)).thenReturn("123456");

        assertThat(verifier.verifyCode(EMAIL, "123456")).isTrue();
        verify(redisTemplate).delete(List.of(CODE_KEY, ATTEMPTS_KEY));
    }

    @Test
    @DisplayName("4번째 실패까지는 코드를 유지하고, 5번째 실패에서 폐기한다")
    void verifyCode_attemptLimit() {
        when(values.get(CODE_KEY)).thenReturn("123456");
        when(values.increment(ATTEMPTS_KEY)).thenReturn(1L, 4L, 5L);

        assertThat(verifier.verifyCode(EMAIL, "000000")).isFalse();
        verify(redisTemplate).expire(ATTEMPTS_KEY, Duration.ofMinutes(3));
        assertThat(verifier.verifyCode(EMAIL, "000000")).isFalse();
        verify(redisTemplate, never()).delete(anyCollection());

        assertThat(verifier.verifyCode(EMAIL, "000000")).isFalse();
        verify(redisTemplate).delete(List.of(CODE_KEY, ATTEMPTS_KEY));
    }

    @Test
    @DisplayName("만료된 코드는 실패한다")
    void verifyCode_expired() {
        assertThat(verifier.verifyCode(EMAIL, "123456")).isFalse();
    }

    @Test
    @DisplayName("인증 완료 토큰은 30분 동안 저장된다")
    void verificationToken() {
        String token = verifier.issueVerificationToken(EMAIL);

        verify(values).set(eq("email-verified-token:" + token), eq(EMAIL), eq(Duration.ofMinutes(30)));
        when(values.get("email-verified-token:" + token)).thenReturn(EMAIL);
        assertThat(verifier.findVerifiedEmail(token)).contains(EMAIL);
        assertThat(verifier.findVerifiedEmail("other")).isEmpty();
    }
}
