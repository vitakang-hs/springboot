package com.hyunsu.springboot.auth;

import com.hyunsu.springboot.auth.infrastructure.oauth.OAuth2LoginSuccessHandler;
import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 구글 인증이 끝난 직후부터의 흐름을 검증한다. (구글 서버와의 통신 자체는 Spring Security 영역이라 제외)
 */
class OAuthLoginIntegrationTest extends IntegrationTest {

    @Autowired OAuth2LoginSuccessHandler successHandler;

    private MockHttpServletResponse googleLogin(String sub, String email) throws Exception {
        List<org.springframework.security.core.GrantedAuthority> authorities = AuthorityUtils.createAuthorityList("OAUTH2_USER");
        var user = new DefaultOAuth2User(authorities, Map.of("sub", sub, "email", email), "sub");
        var response = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response, new OAuth2AuthenticationToken(user, authorities, "google"));
        return response;
    }

    private Integer linkCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_oauth", Integer.class);
    }

    @Test
    @DisplayName("신규 사용자는 이메일이 노출되지 않는 주소로 가입 화면에 가고, 그 토큰으로 가입할 수 있다")
    void newUser_signsUpWithToken() throws Exception {
        String url = googleLogin("google-1", "new@example.com").getRedirectedUrl();

        assertThat(url).startsWith("/signup?").doesNotContain("new@example.com");
        assertThat(memberRepository.count()).isZero();

        String token = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("token");
        mockMvc.perform(json(post("/api/members/signup"), """
                {"username":"newuser","password":"pass1234","email":"new@example.com","emailVerificationToken":"%s"}
                """.formatted(token))).andExpect(status().isOk());

        assertThat(memberRepository.findByUsername("newuser")).isPresent();
    }

    @Test
    @DisplayName("이메일이 같은 기존 회원은 계정이 연동되고 로그인된다. 다시 로그인해도 연동은 하나다")
    void existingMember_isLinkedOnce() throws Exception {
        Member member = createMember("tester");

        MockHttpServletResponse response = googleLogin("google-1", "tester@example.com");
        googleLogin("google-1", "tester@example.com");

        assertThat(response.getRedirectedUrl()).startsWith("/oauth/success?accessToken=");
        String refreshToken = response.getCookie("refreshToken").getValue();
        assertThat(jwtProvider.getMemberId(refreshToken)).isEqualTo(member.getId());
        assertThat(linkCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 연동된 계정은 구글 이메일이 바뀌어도 같은 회원으로 로그인된다")
    void linkedMember_isFoundBySubject() throws Exception {
        Member member = createMember("tester");
        googleLogin("google-1", "tester@example.com");

        MockHttpServletResponse response = googleLogin("google-1", "changed@example.com");

        assertThat(jwtProvider.getMemberId(response.getCookie("refreshToken").getValue())).isEqualTo(member.getId());
    }

    @Test
    @DisplayName("잠긴 계정은 구글로도 로그인되지 않고 안내 화면으로 가며, 잠금 시간이 지나면 로그인된다")
    void lockedMember() throws Exception {
        Member member = createMember("tester");

        lockedSince(member, 5);
        MockHttpServletResponse rejected = googleLogin("google-1", "tester@example.com");
        assertThat(rejected.getRedirectedUrl()).isEqualTo("/?loginError=locked");
        assertThat(rejected.getCookie("refreshToken")).isNull();

        lockedSince(member, 31);
        assertThat(googleLogin("google-1", "tester@example.com").getRedirectedUrl()).startsWith("/oauth/success");
    }
}
