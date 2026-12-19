package com.hyunsu.springboot.global;

import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 화면 주소 연결과 공통 에러 응답 검증 */
class WebIntegrationTest extends IntegrationTest {

    @ParameterizedTest
    @DisplayName("화면 주소는 로그인 없이 열리고 존재하는 HTML로 연결된다")
    @CsvSource({
            "/signup, /html/auth/signup.html",
            "/oauth/success, /html/auth/oauth-success.html",
            "/main, /html/admin/main.html",
            "/board, /html/admin/board/list.html",
            "/board/write, /html/admin/board/write.html",
            "/board/12, /html/admin/board/detail.html",
            "/board/12/edit, /html/admin/board/write.html",
            "/settings, /html/admin/settings.html"
    })
    void pages(String path, String file) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk()).andExpect(forwardedUrl(file));
        mockMvc.perform(get(file)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("없는 주소는 API면 JSON 404, 화면이면 404 페이지로 간다")
    void notFound() throws Exception {
        Member member = createMember("tester");

        mockMvc.perform(as(member, get("/api/nope"))).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").exists());
        mockMvc.perform(get("/nope")).andExpect(redirectedUrl("/error/404"));
    }

    @Test
    @DisplayName("클라이언트가 잘못 보낸 요청은 500이 아니라 4xx로 응답한다")
    void clientErrors() throws Exception {
        Member member = createMember("tester");

        mockMvc.perform(as(member, get("/api/posts/abc"))).andExpect(status().isBadRequest());
        mockMvc.perform(as(member, json(post("/api/posts"), "{broken"))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/members/check-username")).andExpect(status().isBadRequest());
        mockMvc.perform(as(member, delete("/api/posts"))).andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("위조된 토큰은 401이다")
    void forgedToken() throws Exception {
        mockMvc.perform(get("/api/members/me").header("Authorization", "Bearer forged.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }
}
