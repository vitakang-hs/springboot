package com.hyunsu.springboot.common.presentation.controller;

import com.hyunsu.springboot.common.application.command.SystemConfigUpdateCommandService;
import com.hyunsu.springboot.common.application.query.SystemConfigQueryService;
import com.hyunsu.springboot.common.presentation.dto.request.SystemConfigUpdateRequest;
import com.hyunsu.springboot.common.presentation.dto.response.SystemConfigGroupResponse;
import com.hyunsu.springboot.common.presentation.mapper.SystemConfigMapper;
import com.hyunsu.springboot.global.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 관리자 설정 API. SecurityConfig에서 /api/admin/** 전체를 ADMIN 권한으로 제한한다.
 */
@RestController
@RequestMapping("/api/admin/configs")
@RequiredArgsConstructor
public class AdminConfigController {

    private final SystemConfigQueryService systemConfigQueryService;
    private final SystemConfigUpdateCommandService systemConfigUpdateCommandService;
    private final SystemConfigMapper systemConfigMapper;

    /**
     * 설정 그룹과 항목 전체 조회.
     * GET /api/admin/configs
     */
    @GetMapping
    public ApiResponse<List<SystemConfigGroupResponse>> getConfigs() {
        return ApiResponse.success(systemConfigQueryService.getGroups().stream()
                .map(systemConfigMapper::toResponse)
                .toList());
    }

    /**
     * 그룹 단위 일괄 수정. 하나라도 잘못된 값이면 전체가 저장되지 않는다.
     * PUT /api/admin/configs/{groupCode}
     */
    @PutMapping("/{groupCode}")
    public ApiResponse<Void> updateConfigs(
            @PathVariable String groupCode,
            @RequestBody @Valid SystemConfigUpdateRequest request
    ) {
        systemConfigUpdateCommandService.update(systemConfigMapper.toCommand(groupCode, request));
        return ApiResponse.success();
    }
}
