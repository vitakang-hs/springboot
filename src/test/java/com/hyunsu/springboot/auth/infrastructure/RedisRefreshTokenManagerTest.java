package com.hyunsu.springboot.auth.infrastructure;

import com.hyunsu.springboot.auth.infrastructure.redis.RedisRefreshTokenManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisRefreshTokenManagerTest {

    @Mock RedisTemplate<String, String> redisTemplate;
    @Mock ValueOperations<String, String> values;
    RedisRefreshTokenManager manager;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(values);
        manager = new RedisRefreshTokenManager(redisTemplate);
    }

    @Test
    @DisplayName("회원별 키에 만료 시간과 함께 저장하고, 로그아웃 시 지운다")
    void saveAndDelete() {
        manager.save(7L, "token", Duration.ofDays(14));
        manager.delete(7L);

        verify(values).set("refresh-token:7", "token", Duration.ofDays(14));
        verify(redisTemplate).delete("refresh-token:7");
    }

    @Test
    @DisplayName("저장된 토큰과 정확히 같을 때만 유효하다")
    void isValid() {
        when(values.get("refresh-token:7")).thenReturn("token");

        assertThat(manager.isValid(7L, "token")).isTrue();
        assertThat(manager.isValid(7L, "old-token")).isFalse();
        assertThat(manager.isValid(8L, "token")).isFalse();
    }
}
