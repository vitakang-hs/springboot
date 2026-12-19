package com.hyunsu.springboot.global.security;

import com.hyunsu.springboot.global.common.response.ApiResponse;
import com.hyunsu.springboot.global.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * 로그인은 했지만 권한이 부족한 요청(예: 일반 회원의 /api/admin/** 호출)에 공통 포맷으로 403을 응답한다.
 * 로그인하지 않은 요청(401)은 JwtAuthenticationEntryPoint가 담당한다.
 */
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    @Override
    public void handle(
            @NonNull HttpServletRequest request,
            HttpServletResponse response,
            @NonNull AccessDeniedException accessDeniedException
    ) throws IOException {
        ErrorCode errorCode = ErrorCode.ACCESS_DENIED;

        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(jsonMapper.writeValueAsString(
                ApiResponse.fail(errorCode.getStatus(), errorCode.getCode(), errorCode.getMessage())));
    }
}
