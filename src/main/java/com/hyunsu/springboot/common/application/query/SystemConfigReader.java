package com.hyunsu.springboot.common.application.query;

import com.hyunsu.springboot.common.domain.model.entity.SystemConfigItem;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import com.hyunsu.springboot.common.domain.repository.SystemConfigItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 다른 도메인(로그인, 게시판 등)이 설정값을 읽는 창구.
 *
 * 설정 row가 없거나 값이 잘못되어 있어도(DB 직접 수정 등) 로그인 같은 핵심 기능이 멈추지 않도록,
 * SystemConfigKey의 기본값으로 대체하고 경고 로그를 남긴다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SystemConfigReader {

    private final SystemConfigItemRepository systemConfigItemRepository;

    public int getInt(SystemConfigKey key) {
        return read(key).getFirst();
    }

    public List<Integer> getIntList(SystemConfigKey key) {
        return read(key);
    }

    private List<Integer> read(SystemConfigKey key) {
        String value = systemConfigItemRepository.findByConfigKey(key.name())
                .map(SystemConfigItem::getValue)
                .orElse(null);
        try {
            return key.parse(value);
        } catch (IllegalArgumentException e) {
            log.warn("설정값이 없거나 올바르지 않아 기본값을 사용합니다: key={}, value={}, default={}",
                    key, value, key.getDefaultValue());
            return key.parse(key.getDefaultValue());
        }
    }
}
