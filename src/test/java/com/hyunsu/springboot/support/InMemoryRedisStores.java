package com.hyunsu.springboot.support;

import com.hyunsu.springboot.auth.domain.service.RefreshTokenManager;
import com.hyunsu.springboot.member.domain.service.EmailSender;
import com.hyunsu.springboot.member.domain.service.EmailVerifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 통합 테스트용 Redis/메일 대체 구현.
 * Redis 서버 없이 전체 흐름을 검증하기 위한 것으로, TTL/횟수 제한 같은 Redis 구현 세부사항은
 * RedisEmailVerifierTest, RedisRefreshTokenManagerTest에서 따로 검증한다.
 */
@TestConfiguration
public class InMemoryRedisStores {

    @Bean
    @Primary
    public FakeRefreshTokenManager fakeRefreshTokenManager() {
        return new FakeRefreshTokenManager();
    }

    @Bean
    @Primary
    public FakeEmailVerifier fakeEmailVerifier() {
        return new FakeEmailVerifier();
    }

    @Bean
    @Primary
    public FakeEmailSender fakeEmailSender() {
        return new FakeEmailSender();
    }

    public static class FakeRefreshTokenManager implements RefreshTokenManager {
        private final Map<Long, String> tokens = new ConcurrentHashMap<>();

        @Override
        public void save(Long memberId, String refreshToken, Duration validity) {
            tokens.put(memberId, refreshToken);
        }

        @Override
        public boolean isValid(Long memberId, String refreshToken) {
            return refreshToken.equals(tokens.get(memberId));
        }

        @Override
        public void delete(Long memberId) {
            tokens.remove(memberId);
        }

        public void clear() {
            tokens.clear();
        }
    }

    public static class FakeEmailVerifier implements EmailVerifier {
        private static final String CODE = "012345";
        private final Map<String, String> codes = new ConcurrentHashMap<>();
        private final Map<String, String> verified = new ConcurrentHashMap<>();

        @Override
        public Optional<String> issueCode(String email) {
            return codes.putIfAbsent(email, CODE) == null ? Optional.of(CODE) : Optional.empty();
        }

        @Override
        public boolean verifyCode(String email, String code) {
            return codes.remove(email, code);
        }

        @Override
        public String issueVerificationToken(String email) {
            String token = UUID.randomUUID().toString();
            verified.put(token, email);
            return token;
        }

        @Override
        public Optional<String> findVerifiedEmail(String verificationToken) {
            return Optional.ofNullable(verified.get(verificationToken));
        }

        @Override
        public void consumeVerificationToken(String verificationToken) {
            verified.remove(verificationToken);
        }

        public void clear() {
            codes.clear();
            verified.clear();
        }
    }

    public static class FakeEmailSender implements EmailSender {
        private final Map<String, String> sentCodes = new ConcurrentHashMap<>();

        @Override
        public void sendVerificationCode(String to, String code) {
            sentCodes.put(to, code);
        }

        public String lastCodeTo(String email) {
            return sentCodes.get(email);
        }

        public void clear() {
            sentCodes.clear();
        }
    }
}
