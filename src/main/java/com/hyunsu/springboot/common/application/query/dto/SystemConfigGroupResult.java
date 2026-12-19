package com.hyunsu.springboot.common.application.query.dto;

import com.hyunsu.springboot.common.domain.model.entity.SystemConfigItem;

import java.util.List;

/**
 * 설정 그룹과 그 그룹에 속한 항목들 (application 내부 표현).
 */
public record SystemConfigGroupResult(
        String groupCode,
        String label,
        List<SystemConfigItem> items
) {
}
