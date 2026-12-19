package com.hyunsu.springboot.common.presentation.dto.request;

import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

/**
 * 설정 그룹 일괄 수정 요청. 예: { "values": { "LOGIN_MAX_FAIL_COUNT": "5" } }
 * 값의 형식/범위 검증은 SystemConfigKey가 담당한다.
 */
public record SystemConfigUpdateRequest(
        @NotEmpty(message = "변경할 설정값이 없습니다.")
        Map<String, String> values
) {
}
