package com.hyunsu.springboot.support;

import com.hyunsu.springboot.auth.infrastructure.jwt.JwtProvider;
import com.hyunsu.springboot.global.security.crypto.AesGcmCryptoService;
import com.hyunsu.springboot.global.security.crypto.EmailHasher;
import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.member.domain.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * HTTP 요청부터 DB까지 실제로 거치는 통합 테스트의 공통 기반.
 *
 * 테스트에 @Transactional을 붙이지 않는다. 바깥 트랜잭션이 있으면 서비스의 커밋/롤백이 실제와 달라져,
 * "예외가 나면서 저장한 값이 롤백되는" 종류의 버그를 놓치기 때문이다. 대신 매 테스트 전에 데이터를 비운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(InMemoryRedisStores.class)
public abstract class IntegrationTest {

    protected static final String PASSWORD = "pass1234";

    @Autowired protected WebApplicationContext context;
    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired protected MemberRepository memberRepository;
    @Autowired protected JwtProvider jwtProvider;
    @Autowired protected InMemoryRedisStores.FakeRefreshTokenManager refreshTokens;
    @Autowired protected InMemoryRedisStores.FakeEmailVerifier emailVerifier;
    @Autowired protected InMemoryRedisStores.FakeEmailSender emailSender;
    @Autowired private Clock clock;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AesGcmCryptoService cryptoService;
    @Autowired private EmailHasher emailHasher;

    protected MockMvc mockMvc;

    @BeforeEach
    void resetState() throws SQLException {
        // 설정이 잘못되어 개발 DB에 연결된 상태라면 데이터를 지우기 전에 중단한다
        try (Connection connection = jdbcTemplate.getDataSource().getConnection()) {
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:h2:mem:");
        }
        for (String table : new String[]{"comment", "post", "member_history", "member_oauth", "member"}) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("UPDATE system_config_item SET value = '5' WHERE config_key IN ('LOGIN_MAX_FAIL_COUNT', 'NOTICE_MAX_COUNT')");
        jdbcTemplate.update("UPDATE system_config_item SET value = '30' WHERE config_key = 'LOGIN_LOCK_MINUTES'");
        jdbcTemplate.update("UPDATE system_config_item SET value = '10,20,50,100' WHERE config_key = 'POST_PAGE_SIZE_OPTIONS'");
        refreshTokens.clear();
        emailVerifier.clear();
        emailSender.clear();

        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    protected Member createMember(String username) {
        String email = username + "@example.com";
        return memberRepository.save(Member.register(
                username, passwordEncoder.encode(PASSWORD), cryptoService.encrypt(email), emailHasher.hash(email)));
    }

    /** 실제로 기다리지 않고 시간이 지난 상황을 만들기 위해, 잠긴 시각을 과거로 옮긴다 */
    protected void lockedSince(Member member, int minutesAgo) {
        jdbcTemplate.update("UPDATE member SET status = 'LOCKED', login_fail_count = 5, locked_at = ? WHERE id = ?",
                LocalDateTime.now(clock).minusMinutes(minutesAgo), member.getId());
    }

    protected Member createAdmin(String username) {
        Member member = createMember(username);
        jdbcTemplate.update("UPDATE member SET role = 'ADMIN' WHERE id = ?", member.getId());
        return memberRepository.findById(member.getId()).orElseThrow();
    }

    protected MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        String token = jwtProvider.createAccessToken(member.getId(), member.getRole().name());
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
