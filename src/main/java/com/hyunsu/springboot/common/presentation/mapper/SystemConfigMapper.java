package com.hyunsu.springboot.common.presentation.mapper;

import com.hyunsu.springboot.common.application.command.dto.SystemConfigUpdateCommand;
import com.hyunsu.springboot.common.application.query.dto.SystemConfigGroupResult;
import com.hyunsu.springboot.common.domain.model.entity.SystemConfigItem;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import com.hyunsu.springboot.common.presentation.dto.request.SystemConfigUpdateRequest;
import com.hyunsu.springboot.common.presentation.dto.response.SystemConfigGroupResponse;
import org.springframework.stereotype.Component;

@Component
public class SystemConfigMapper {

    public SystemConfigUpdateCommand toCommand(String groupCode, SystemConfigUpdateRequest request) {
        return new SystemConfigUpdateCommand(groupCode, request.values());
    }

    public SystemConfigGroupResponse toResponse(SystemConfigGroupResult result) {
        return new SystemConfigGroupResponse(
                result.groupCode(),
                result.label(),
                result.items().stream().map(this::toItem).toList()
        );
    }

    private SystemConfigGroupResponse.Item toItem(SystemConfigItem item) {
        return new SystemConfigGroupResponse.Item(
                item.getConfigKey(),
                item.getLabel(),
                item.getValue(),
                item.getValueType().name(),
                SystemConfigKey.fromKey(item.getConfigKey()).map(SystemConfigKey::describeRule).orElse("")
        );
    }
}
