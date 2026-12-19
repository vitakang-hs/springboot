package com.hyunsu.springboot.common.application.command;

import com.hyunsu.springboot.common.application.command.dto.SystemConfigUpdateCommand;
import com.hyunsu.springboot.common.domain.model.entity.SystemConfigItem;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import com.hyunsu.springboot.common.domain.repository.SystemConfigItemRepository;
import com.hyunsu.springboot.global.exception.CustomException;
import com.hyunsu.springboot.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 설정값 수정 Command 처리.
 *
 * 화면의 "저장" 버튼 하나가 그룹 안의 여러 항목을 함께 저장하므로 그룹 단위로 받는다.
 * 하나라도 잘못되면 예외로 전체가 롤백되어, 일부만 저장된 상태가 남지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SystemConfigUpdateCommandService {

    private final SystemConfigItemRepository systemConfigItemRepository;

    public void update(SystemConfigUpdateCommand command) {
        command.values().forEach((configKey, value) -> updateItem(command.groupCode(), configKey, value));
    }

    private void updateItem(String groupCode, String configKey, String value) {
        SystemConfigItem item = systemConfigItemRepository.findByConfigKey(configKey)
                .filter(found -> found.getGroupCode().equals(groupCode))
                .orElseThrow(() -> new CustomException(ErrorCode.CONFIG_NOT_FOUND));
        SystemConfigKey key = SystemConfigKey.fromKey(configKey)
                .orElseThrow(() -> new CustomException(ErrorCode.CONFIG_NOT_FOUND));

        try {
            item.changeValue(key.normalize(value));
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.CONFIG_VALUE_INVALID, item.getLabel() + ": " + e.getMessage());
        }
    }
}
