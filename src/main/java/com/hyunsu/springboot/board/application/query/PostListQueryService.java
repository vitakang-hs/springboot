package com.hyunsu.springboot.board.application.query;

import com.hyunsu.springboot.board.application.query.dto.PostListResult;
import com.hyunsu.springboot.board.application.query.dto.PostSearchCondition;
import com.hyunsu.springboot.board.domain.repository.PostQueryRepository;
import com.hyunsu.springboot.common.application.query.SystemConfigReader;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PostListQueryService {

    private final PostQueryRepository postQueryRepository;
    private final SystemConfigReader systemConfigReader;

    public Page<PostListResult> getPostList(PostSearchCondition condition, Pageable pageable) {
        return postQueryRepository.findPostList(
                condition, pageable, systemConfigReader.getInt(SystemConfigKey.NOTICE_MAX_COUNT));
    }

    /**
     * 목록 화면의 페이지 크기 선택지 (관리자 설정값).
     */
    public List<Integer> getPageSizeOptions() {
        return systemConfigReader.getIntList(SystemConfigKey.POST_PAGE_SIZE_OPTIONS);
    }
}
