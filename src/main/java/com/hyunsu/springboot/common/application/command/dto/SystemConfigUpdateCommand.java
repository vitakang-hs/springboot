package com.hyunsu.springboot.common.application.command.dto;

import java.util.Map;

/**
 * 설정 그룹 단위 일괄 수정 Command.
 *
 * @param groupCode 수정할 그룹
 * @param values    설정 키 → 새 값
 */
public record SystemConfigUpdateCommand(
        String groupCode,
        Map<String, String> values
) {
}
