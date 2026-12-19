package com.hyunsu.springboot.common;

import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SystemConfigKeyTest {

    @ParameterizedTest(name = "{0}: \"{1}\" → \"{2}\"")
    @DisplayName("허용되는 값은 공백/중복을 정리하고 정렬한 표준 형태로 바뀐다")
    @CsvSource(ignoreLeadingAndTrailingWhitespace = false, value = {
            "LOGIN_MAX_FAIL_COUNT,' 3 ',3",
            "LOGIN_MAX_FAIL_COUNT,007,7",
            "LOGIN_MAX_FAIL_COUNT,1,1",
            "LOGIN_MAX_FAIL_COUNT,100,100",
            "NOTICE_MAX_COUNT,0,0",
            "POST_PAGE_SIZE_OPTIONS,' 50, 10,10 ','10,50'",
            "POST_PAGE_SIZE_OPTIONS,'1,2,3,4,5,6,7,8,9,10','1,2,3,4,5,6,7,8,9,10'"
    })
    void normalize(SystemConfigKey key, String input, String expected) {
        assertThat(key.normalize(input)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}: \"{1}\"")
    @DisplayName("형식이나 범위를 벗어난 값은 거부한다")
    @CsvSource(nullValues = "NULL", value = {
            "LOGIN_MAX_FAIL_COUNT,NULL",
            "LOGIN_MAX_FAIL_COUNT,''",
            "LOGIN_MAX_FAIL_COUNT,abc",
            "LOGIN_MAX_FAIL_COUNT,0",
            "LOGIN_MAX_FAIL_COUNT,101",
            "LOGIN_MAX_FAIL_COUNT,-1",
            "LOGIN_MAX_FAIL_COUNT,1.5",
            "LOGIN_MAX_FAIL_COUNT,99999999999999999999",
            "LOGIN_MAX_FAIL_COUNT,'5,6'",
            "NOTICE_MAX_COUNT,51",
            "POST_PAGE_SIZE_OPTIONS,'10,,20'",
            "POST_PAGE_SIZE_OPTIONS,'10,20,'",
            "POST_PAGE_SIZE_OPTIONS,'10,101'",
            "POST_PAGE_SIZE_OPTIONS,'1,2,3,4,5,6,7,8,9,10,11'"
    })
    void reject(SystemConfigKey key, String input) {
        assertThatThrownBy(() -> key.normalize(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(key.describeRule());
    }

    @ParameterizedTest
    @DisplayName("모든 키의 기본값은 스스로의 규칙을 만족한다")
    @EnumSource(SystemConfigKey.class)
    void defaultValueIsValid(SystemConfigKey key) {
        assertThat(key.normalize(key.getDefaultValue())).isEqualTo(key.getDefaultValue());
    }
}
