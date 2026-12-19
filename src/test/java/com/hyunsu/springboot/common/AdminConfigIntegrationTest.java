package com.hyunsu.springboot.common;

import com.hyunsu.springboot.common.application.query.SystemConfigReader;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import com.hyunsu.springboot.common.domain.repository.SystemConfigItemRepository;
import com.hyunsu.springboot.member.domain.model.entity.Member;
import com.hyunsu.springboot.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminConfigIntegrationTest extends IntegrationTest {

    @Autowired SystemConfigReader systemConfigReader;
    @Autowired SystemConfigItemRepository systemConfigItemRepository;

    private Member admin;

    @BeforeEach
    void setUp() {
        admin = createAdmin("admin");
    }

    private ResultActions update(Member member, String groupCode, String values) throws Exception {
        return mockMvc.perform(as(member,
                json(put("/api/admin/configs/" + groupCode), "{\"values\":{" + values + "}}")));
    }

    private String valueOf(SystemConfigKey key) {
        return systemConfigItemRepository.findByConfigKey(key.name()).orElseThrow().getValue();
    }

    @Test
    @DisplayName("관리자는 그룹과 항목을 정렬 순서대로 조회한다")
    void getConfigs() throws Exception {
        mockMvc.perform(as(admin, get("/api/admin/configs")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].groupCode", contains("LOGIN", "BOARD")))
                .andExpect(jsonPath("$.data[1].items[*].configKey", contains("NOTICE_MAX_COUNT", "POST_PAGE_SIZE_OPTIONS")))
                .andExpect(jsonPath("$.data[0].items[0].value").value("5"))
                .andExpect(jsonPath("$.data[0].items[0].hint").isNotEmpty());
    }

    @Test
    @DisplayName("비로그인은 401, 일반 회원은 403이고 값은 바뀌지 않는다")
    void onlyAdminCanAccess() throws Exception {
        Member user = createMember("user01");

        mockMvc.perform(get("/api/admin/configs")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(user, get("/api/admin/configs")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_005"));
        update(user, "LOGIN", "\"LOGIN_MAX_FAIL_COUNT\":\"9\"").andExpect(status().isForbidden());

        assertThat(valueOf(SystemConfigKey.LOGIN_MAX_FAIL_COUNT)).isEqualTo("5");
    }

    @Test
    @DisplayName("그룹의 여러 값을 한 번에 저장하고, 표준 형태로 정리한다")
    void update_success() throws Exception {
        update(admin, "BOARD", "\"NOTICE_MAX_COUNT\":\" 3 \",\"POST_PAGE_SIZE_OPTIONS\":\"30, 5,5\"")
                .andExpect(status().isOk());

        assertThat(valueOf(SystemConfigKey.NOTICE_MAX_COUNT)).isEqualTo("3");
        assertThat(valueOf(SystemConfigKey.POST_PAGE_SIZE_OPTIONS)).isEqualTo("5,30");
    }

    @Test
    @DisplayName("하나라도 잘못된 값이면 함께 보낸 올바른 값도 저장되지 않는다")
    void update_isAtomic() throws Exception {
        update(admin, "BOARD", "\"NOTICE_MAX_COUNT\":\"3\",\"POST_PAGE_SIZE_OPTIONS\":\"abc\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONFIG_002"))
                .andExpect(jsonPath("$.message", containsString("페이지 크기 선택지")));

        assertThat(valueOf(SystemConfigKey.NOTICE_MAX_COUNT)).isEqualTo("5");
        assertThat(valueOf(SystemConfigKey.POST_PAGE_SIZE_OPTIONS)).isEqualTo("10,20,50,100");
    }

    @Test
    @DisplayName("없는 키, 다른 그룹의 키는 404, 빈 요청은 400이다")
    void update_invalidTarget() throws Exception {
        for (String key : Arrays.asList("UNKNOWN", "NOTICE_MAX_COUNT")) {
            update(admin, "LOGIN", "\"" + key + "\":\"3\"")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CONFIG_001"));
        }
        update(admin, "LOGIN", "").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DB 값이 잘못되어 있으면 기본값으로 동작한다")
    void reader_fallsBackToDefault() {
        jdbcTemplate.update("UPDATE system_config_item SET value = 'broken'");

        assertThat(systemConfigReader.getInt(SystemConfigKey.LOGIN_MAX_FAIL_COUNT)).isEqualTo(5);
        assertThat(systemConfigReader.getIntList(SystemConfigKey.POST_PAGE_SIZE_OPTIONS))
                .isEqualTo(List.of(10, 20, 50, 100));
    }
}
