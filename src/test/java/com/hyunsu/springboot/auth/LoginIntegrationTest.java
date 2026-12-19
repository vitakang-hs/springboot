package com.hyunsu.springboot.auth;

import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.member.domain.model.vo.MemberStatus;
import com.hyunsu.springboot.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginIntegrationTest extends IntegrationTest {

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(json(post("/api/auth/login"),
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)));
    }

    @Test
    @DisplayName("비밀번호를 틀리면 실패 횟수와 이력이 DB에 남는다 (예외로 롤백되지 않는다)")
    void failure_isPersisted() throws Exception {
        Member member = createMember("tester");

        login("tester", "wrong").andExpect(status().isUnauthorized());

        assertThat(memberRepository.findById(member.getId()).orElseThrow().getLoginFailCount()).isEqualTo((short) 1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_history WHERE member_id = ? AND success = FALSE",
                Integer.class, member.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("기본 설정(5회)만큼 틀리면 계정이 잠기고 맞는 비밀번호로도 로그인할 수 없다")
    void locksAfterFiveFailures() throws Exception {
        Member member = createMember("tester");

        for (int i = 0; i < 5; i++) {
            login("tester", "wrong").andExpect(status().isUnauthorized());
        }

        login("tester", PASSWORD).andExpect(status().isLocked()).andExpect(jsonPath("$.code").value("AUTH_002"));
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getStatus()).isEqualTo(MemberStatus.LOCKED);
    }

    @Test
    @DisplayName("관리자가 바꾼 실패 허용 횟수가 바로 적용된다")
    void lockLimitFollowsConfig() throws Exception {
        createMember("tester");
        jdbcTemplate.update("UPDATE system_config_item SET value = '2' WHERE config_key = 'LOGIN_MAX_FAIL_COUNT'");

        login("tester", "wrong").andExpect(status().isUnauthorized());
        login("tester", "wrong").andExpect(status().isUnauthorized());

        login("tester", PASSWORD).andExpect(status().isLocked());
    }

    @Test
    @DisplayName("로그인에 성공하면 실패 횟수가 초기화된다")
    void successResetsFailCount() throws Exception {
        Member member = createMember("tester");

        login("tester", "wrong");
        login("tester", PASSWORD).andExpect(status().isOk());

        assertThat(memberRepository.findById(member.getId()).orElseThrow().getLoginFailCount()).isZero();
    }

    @Test
    @DisplayName("없는 아이디와 틀린 비밀번호는 같은 응답이다 (아이디 존재 여부 노출 방지)")
    void unknownUserLooksLikeWrongPassword() throws Exception {
        createMember("tester");

        login("nobody", "wrong").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_001"));
        login("tester", "wrong").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_001"));
    }

    @Test
    @DisplayName("Refresh Token은 본문에 담지 않고 HttpOnly, SameSite=Strict 쿠키로만 준다")
    void refreshTokenIsHttpOnlyCookie() throws Exception {
        createMember("tester");

        MockHttpServletResponse response = login("tester", PASSWORD).andReturn().getResponse();
        Cookie cookie = response.getCookie("refreshToken");

        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("SameSite=Strict");
        assertThat(response.getContentAsString()).doesNotContain(cookie.getValue());
    }

    @Test
    @DisplayName("재발급받은 Access Token으로 API를 쓸 수 있고, 로그아웃하면 재발급이 막힌다")
    void reissueAndLogout() throws Exception {
        Member member = createMember("tester");
        Cookie cookie = login("tester", PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        String body = mockMvc.perform(post("/api/auth/reissue").cookie(cookie))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String accessToken = JsonPath.read(body, "$.data.accessToken");

        mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("tester"))
                .andExpect(jsonPath("$.data.email").value("tester@example.com"))
                .andExpect(jsonPath("$.data.role").value("USER"));

        mockMvc.perform(as(member, post("/api/auth/logout"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/reissue").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("쿠키가 없거나 위조되었거나 계정이 잠겼으면 재발급하지 않는다")
    void reissueRejected() throws Exception {
        Member member = createMember("tester");
        Cookie cookie = login("tester", PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        mockMvc.perform(post("/api/auth/reissue")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/reissue").cookie(new Cookie("refreshToken", "forged")))
                .andExpect(status().isUnauthorized());

        jdbcTemplate.update("UPDATE member SET status = 'LOCKED' WHERE id = ?", member.getId());
        mockMvc.perform(post("/api/auth/reissue").cookie(cookie)).andExpect(status().isLocked());
    }

    @Test
    @DisplayName("잠긴 동안에는 남은 시간을 안내하고, 잠금 시간이 지나면 자동으로 풀려 로그인된다")
    void unlocksAfterLockMinutes() throws Exception {
        Member member = createMember("tester");

        lockedSince(member, 20);
        login("tester", PASSWORD).andExpect(status().isLocked())
                .andExpect(jsonPath("$.message", containsString("약 10분 후")));

        lockedSince(member, 30);
        login("tester", PASSWORD).andExpect(status().isOk());

        Member unlocked = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(unlocked.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(unlocked.getLockedAt()).isNull();
    }

    @Test
    @DisplayName("풀린 직후 틀려도 바로 다시 잠기지 않고 1회부터 다시 센다")
    void failureAfterUnlockStartsFromOne() throws Exception {
        Member member = createMember("tester");
        lockedSince(member, 31);

        login("tester", "wrong").andExpect(status().isUnauthorized());

        Member after = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(after.getLoginFailCount()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("관리자가 바꾼 잠금 시간이 이미 잠긴 계정에도 바로 적용된다")
    void lockMinutesFollowConfig() throws Exception {
        lockedSince(createMember("tester"), 10);
        login("tester", PASSWORD).andExpect(status().isLocked());

        jdbcTemplate.update("UPDATE system_config_item SET value = '5' WHERE config_key = 'LOGIN_LOCK_MINUTES'");

        login("tester", PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("잠긴 동안 맞는/틀린 비밀번호를 넣어도 잠금 시간이 늘어나지 않는다")
    void attemptsWhileLockedDoNotExtendLock() throws Exception {
        Member member = createMember("tester");
        lockedSince(member, 20);
        var lockedAt = memberRepository.findById(member.getId()).orElseThrow().getLockedAt();

        login("tester", "wrong").andExpect(status().isLocked());

        assertThat(memberRepository.findById(member.getId()).orElseThrow().getLockedAt()).isEqualTo(lockedAt);
    }

    @Test
    @DisplayName("DB에서 직접 잠근 계정(잠금 시각 없음)은 자동으로 풀리지 않는다")
    void manualLockIsPermanent() throws Exception {
        Member member = createMember("tester");
        jdbcTemplate.update("UPDATE member SET status = 'LOCKED' WHERE id = ?", member.getId());

        login("tester", PASSWORD).andExpect(status().isLocked())
                .andExpect(jsonPath("$.message", not(containsString("분 후"))));
    }

    @Test
    @DisplayName("잠금 시간이 지나면 기존 로그인의 토큰 재발급도 다시 된다")
    void reissueWorksAfterUnlock() throws Exception {
        Member member = createMember("tester");
        Cookie cookie = login("tester", PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        lockedSince(member, 5);
        mockMvc.perform(post("/api/auth/reissue").cookie(cookie)).andExpect(status().isLocked());

        lockedSince(member, 31);
        mockMvc.perform(post("/api/auth/reissue").cookie(cookie)).andExpect(status().isOk());
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }
}
