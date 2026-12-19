package com.hyunsu.springboot.member;

import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignupIntegrationTest extends IntegrationTest {

    private static final String EMAIL = "new@example.com";

    private ResultActions sendCode(String email) throws Exception {
        return mockMvc.perform(post("/api/members/email/send-code").param("email", email));
    }

    private ResultActions verifyCode(String email, String code) throws Exception {
        return mockMvc.perform(json(post("/api/members/email/verify-code"),
                "{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code)));
    }

    private ResultActions signup(String username, String password, String email, String token) throws Exception {
        return mockMvc.perform(json(post("/api/members/signup"), """
                {"username":"%s","password":"%s","email":"%s","emailVerificationToken":"%s"}
                """.formatted(username, password, email, token)));
    }

    private String verifiedToken(String email) throws Exception {
        sendCode(email).andExpect(status().isOk());
        String body = verifyCode(email, emailSender.lastCodeTo(email))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.verificationToken");
    }

    @Test
    @DisplayName("인증코드 발송 → 검증 → 가입 → 로그인까지 이어지고, 개인정보는 암호화되어 저장된다")
    void fullFlow() throws Exception {
        signup("newuser", PASSWORD, EMAIL, verifiedToken(EMAIL)).andExpect(status().isOk());

        Member member = memberRepository.findByUsername("newuser").orElseThrow();
        assertThat(member.getPassword()).doesNotContain(PASSWORD);
        assertThat(member.getEmail()).doesNotContain(EMAIL);
        mockMvc.perform(json(post("/api/auth/login"), "{\"username\":\"newuser\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("인증코드는 메일로만 보내고 응답에는 담지 않는다")
    void codeIsNotExposed() throws Exception {
        String body = sendCode(EMAIL).andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(emailSender.lastCodeTo(EMAIL));
    }

    @Test
    @DisplayName("연속 발송은 429, 잘못된 이메일 형식은 400이다")
    void sendCode_rejected() throws Exception {
        sendCode(EMAIL).andExpect(status().isOk());

        sendCode(EMAIL).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("MEMBER_006"));
        sendCode("not-an-email").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("틀린 인증코드로는 토큰을 받을 수 없다")
    void wrongCode() throws Exception {
        sendCode(EMAIL);

        verifyCode(EMAIL, "999999")
                .andExpect(jsonPath("$.data.verified").value(false))
                .andExpect(jsonPath("$.data.verificationToken").doesNotExist());
    }

    @Test
    @DisplayName("API를 직접 호출해 인증을 건너뛰거나 남의 이메일로 가입할 수 없다")
    void cannotBypassVerification() throws Exception {
        signup("attacker", PASSWORD, EMAIL, "").andExpect(status().isBadRequest());
        signup("attacker", PASSWORD, EMAIL, "fake-token").andExpect(jsonPath("$.code").value("MEMBER_005"));
        signup("attacker", PASSWORD, "victim@example.com", verifiedToken(EMAIL))
                .andExpect(jsonPath("$.code").value("MEMBER_004"));

        assertThat(memberRepository.count()).isZero();
    }

    @Test
    @DisplayName("한 번 쓴 인증 토큰은 다시 쓸 수 없다")
    void tokenIsSingleUse() throws Exception {
        String token = verifiedToken(EMAIL);
        signup("newuser", PASSWORD, EMAIL, token).andExpect(status().isOk());

        signup("another", PASSWORD, EMAIL, token).andExpect(jsonPath("$.code").value("MEMBER_005"));
    }

    @Test
    @DisplayName("이미 쓰는 아이디나 이메일로는 가입할 수 없다")
    void duplicates() throws Exception {
        createMember("tester");

        signup("tester", PASSWORD, EMAIL, verifiedToken(EMAIL)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_002"));
        signup("newuser", PASSWORD, "tester@example.com", verifiedToken("tester@example.com"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MEMBER_003"));
    }

    @Test
    @DisplayName("아이디/비밀번호 형식이 맞지 않으면 400이다")
    void invalidFormat() throws Exception {
        String token = verifiedToken(EMAIL);

        signup("abc", PASSWORD, EMAIL, token).andExpect(status().isBadRequest());
        signup("한글아이디", PASSWORD, EMAIL, token).andExpect(status().isBadRequest());
        signup("newuser", "12345", EMAIL, token).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("아이디 중복확인")
    void checkUsername() throws Exception {
        createMember("tester");

        mockMvc.perform(get("/api/members/check-username").param("username", "tester"))
                .andExpect(jsonPath("$.data.*").value(false));
        mockMvc.perform(get("/api/members/check-username").param("username", "newuser"))
                .andExpect(jsonPath("$.data.*").value(true));
    }
}
