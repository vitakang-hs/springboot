package com.hyunsu.springboot.global;

import com.hyunsu.springboot.global.config.properties.CryptoProperties;
import com.hyunsu.springboot.global.security.crypto.AesGcmCryptoService;
import com.hyunsu.springboot.global.security.crypto.EmailHasher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoTest {

    private static CryptoProperties properties(String secret) {
        return new CryptoProperties(new CryptoProperties.Aes(secret, "salt"), new CryptoProperties.Hash(secret));
    }

    @Test
    @DisplayName("암호화한 값은 복호화하면 원래대로 돌아오고, 같은 값도 매번 다르게 암호화된다")
    void encryptDecrypt() {
        AesGcmCryptoService crypto = new AesGcmCryptoService(properties("key"));
        String first = crypto.encrypt("한글@example.com");

        assertThat(crypto.decrypt(first)).isEqualTo("한글@example.com");
        assertThat(crypto.encrypt("한글@example.com")).isNotEqualTo(first);
    }

    @Test
    @DisplayName("변조된 암호문이나 다른 키로는 복호화할 수 없다")
    void tampered() {
        AesGcmCryptoService crypto = new AesGcmCryptoService(properties("key"));
        AesGcmCryptoService otherKey = new AesGcmCryptoService(properties("other"));
        String encrypted = crypto.encrypt("user@example.com");
        byte[] bytes = Base64.getDecoder().decode(encrypted);
        bytes[bytes.length - 1] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> crypto.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> otherKey.decrypt(encrypted)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("이메일 해시는 같은 입력에 항상 같고, salt가 다르면 달라진다")
    void emailHash() {
        EmailHasher hasher = new EmailHasher(properties("salt-a"));

        assertThat(hasher.hash("user@example.com")).hasSize(64).isEqualTo(hasher.hash("user@example.com"));
        assertThat(hasher.hash("other@example.com")).isNotEqualTo(hasher.hash("user@example.com"));
        assertThat(new EmailHasher(properties("salt-b")).hash("user@example.com")).isNotEqualTo(hasher.hash("user@example.com"));
    }
}
