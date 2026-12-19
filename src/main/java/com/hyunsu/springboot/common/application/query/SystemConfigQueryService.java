package com.hyunsu.springboot.common.application.query;

import com.hyunsu.springboot.common.application.query.dto.SystemConfigGroupResult;
import com.hyunsu.springboot.common.domain.repository.SystemConfigGroupRepository;
import com.hyunsu.springboot.common.domain.repository.SystemConfigItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 관리자 설정 화면용 조회. 활성 그룹과 각 그룹의 항목을 정렬 순서대로 반환한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SystemConfigQueryService {

    private final SystemConfigGroupRepository systemConfigGroupRepository;
    private final SystemConfigItemRepository systemConfigItemRepository;

    public List<SystemConfigGroupResult> getGroups() {
        return systemConfigGroupRepository.findByEnabledTrueOrderBySortOrderAsc().stream()
                .map(group -> new SystemConfigGroupResult(
                        group.getGroupCode(),
                        group.getLabel(),
                        systemConfigItemRepository.findByGroupCodeOrderBySortOrderAsc(group.getGroupCode())
                ))
                .toList();
    }
}
