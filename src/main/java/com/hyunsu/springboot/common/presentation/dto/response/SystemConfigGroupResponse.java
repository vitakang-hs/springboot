package com.hyunsu.springboot.common.presentation.dto.response;

import java.util.List;

/**
 * 설정 그룹 응답. 화면의 좌측 메뉴 하나와 그 안의 입력 항목들에 대응한다.
 */
public record SystemConfigGroupResponse(
        String groupCode,
        String label,
        List<Item> items
) {

    /**
     * @param valueType TEXT / LIST
     * @param hint      입력 규칙 안내 문구
     */
    public record Item(
            String configKey,
            String label,
            String value,
            String valueType,
            String hint
    ) {
    }
}
