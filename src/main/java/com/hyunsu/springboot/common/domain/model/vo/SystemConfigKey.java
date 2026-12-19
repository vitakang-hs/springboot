package com.hyunsu.springboot.common.domain.model.vo;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 코드에서 실제로 사용하는 설정 키와, 키별로 허용되는 값의 규칙.
 *
 * 설정값은 DB에 문자열로 저장되지만 아무 값이나 허용하면 로그인/게시판 동작이 깨지므로
 * (예: 로그인 실패 허용 횟수에 "abc"), 저장 전에 여기 정의된 범위로 검증한다.
 * 새 설정 항목은 마이그레이션(INSERT)과 이 enum에 함께 추가한다. 상수명이 config_key와 일치해야 한다.
 */
@Getter
public enum SystemConfigKey {

    LOGIN_MAX_FAIL_COUNT(ConfigValueType.TEXT, "5", 1, 100),
    LOGIN_LOCK_MINUTES(ConfigValueType.TEXT, "30", 1, 1440),
    NOTICE_MAX_COUNT(ConfigValueType.TEXT, "5", 0, 50),
    POST_PAGE_SIZE_OPTIONS(ConfigValueType.LIST, "10,20,50,100", 1, 100);

    private static final int MAX_LIST_SIZE = 10;
    private static final Pattern NUMBER = Pattern.compile("\\d{1,9}");

    private final ConfigValueType valueType;
    private final String defaultValue;
    private final int min;
    private final int max;

    SystemConfigKey(ConfigValueType valueType, String defaultValue, int min, int max) {
        this.valueType = valueType;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
    }

    public static Optional<SystemConfigKey> fromKey(String configKey) {
        return Arrays.stream(values()).filter(key -> key.name().equals(configKey)).findFirst();
    }

    /**
     * 문자열 값을 검증하고 정수 목록으로 해석한다. TEXT는 항상 원소 1개, LIST는 중복 제거 후 오름차순.
     *
     * @throws IllegalArgumentException 규칙에 맞지 않는 값 (메시지는 화면에 그대로 보여줄 수 있는 문구)
     */
    public List<Integer> parse(String rawValue) {
        String value = rawValue == null ? "" : rawValue;
        if (valueType == ConfigValueType.TEXT) {
            return List.of(parseNumber(value));
        }

        List<Integer> numbers = Arrays.stream(value.split(",", -1))
                .map(this::parseNumber)
                .distinct()
                .sorted()
                .toList();
        if (numbers.size() > MAX_LIST_SIZE) {
            throw new IllegalArgumentException(describeRule());
        }
        return numbers;
    }

    /**
     * 검증 후 DB에 저장할 표준 형태로 바꾼다. 예: " 50, 10,10" → "10,50"
     */
    public String normalize(String rawValue) {
        return parse(rawValue).stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    /**
     * 입력 규칙 안내 문구. 설정 화면의 도움말과 검증 실패 메시지에 함께 쓴다.
     */
    public String describeRule() {
        return valueType == ConfigValueType.TEXT
                ? "%d~%d 사이의 숫자를 입력해 주세요.".formatted(min, max)
                : "%d~%d 사이의 숫자를 쉼표로 구분해 최대 %d개까지 입력해 주세요.".formatted(min, max, MAX_LIST_SIZE);
    }

    private int parseNumber(String text) {
        String trimmed = text.trim();
        if (!NUMBER.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(describeRule());
        }
        int number = Integer.parseInt(trimmed);
        if (number < min || number > max) {
            throw new IllegalArgumentException(describeRule());
        }
        return number;
    }
}
