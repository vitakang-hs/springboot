package com.hyunsu.springboot.auth.infrastructure;

import com.hyunsu.springboot.auth.infrastructure.jwt.JwtProvider;
import com.hyunsu.springboot.global.config.properties.JwtProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static JwtProvider provider(String secretSeed, long accessMinutes) {
        return new JwtProvider(new JwtProperties(secretSeed.repeat(64), accessMinutes, 14));
    }

    @Test
    @DisplayName("발급한 토큰에서 회원 ID와 권한을 꺼낼 수 있고, 유효 시간이 설정과 같다")
    void roundTrip() {
        JwtProvider jwt = provider("a", 30);
        String token = jwt.createAccessToken(7L, "ADMIN");

        assertThat(jwt.isValid(token)).isTrue();
        assertThat(jwt.getMemberId(token)).isEqualTo(7L);
        assertThat(jwt.getRole(token)).isEqualTo("ADMIN");
        var claims = jwt.parseClaims(token);
        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()))
                .isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    @DisplayName("만료된 토큰, 다른 키로 서명한 토큰, 토큰이 아닌 값은 유효하지 않다")
    void invalidTokens() {
        JwtProvider jwt = provider("a", 30);

        assertThat(jwt.isValid(provider("a", -1).createAccessToken(7L, "USER"))).isFalse();
        assertThat(jwt.isValid(provider("b", 30).createAccessToken(7L, "ADMIN"))).isFalse();
        assertThat(jwt.isValid("not-a-token")).isFalse();
        assertThat(jwt.isValid("")).isFalse();
    }
}
