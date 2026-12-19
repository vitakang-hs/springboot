package com.hyunsu.springboot.member.application.command;

import com.hyunsu.springboot.common.application.query.SystemConfigReader;
import com.hyunsu.springboot.common.domain.model.vo.SystemConfigKey;
import com.hyunsu.springboot.global.exception.CustomException;
import com.hyunsu.springboot.global.exception.ErrorCode;
import com.hyunsu.springboot.member.domain.model.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 계정 잠금/자동 해제 정책 (관리자 설정값 LOGIN_MAX_FAIL_COUNT, LOGIN_LOCK_MINUTES 적용).
 *
 * 로그인, 토큰 재발급, 구글 로그인이 모두 같은 기준으로 잠금을 판단하도록 한곳에 모았다.
 * 잠금 해제는 별도 스케줄러 없이, 잠금 시간이 지난 뒤 처음 접근할 때 처리한다.
 * 넘겨받은 Member의 변경이 저장되어야 하므로 호출하는 쪽의 트랜잭션 안에서만 쓸 수 있다.
 * (noRollbackFor: 잠금 예외가 호출한 쪽의 트랜잭션까지 롤백 대상으로 만들지 않게 한다)
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = CustomException.class)
public class AccountLockService {

    private final SystemConfigReader systemConfigReader;
    private final Clock clock;

    /**
     * 로그인 가능한 상태인지 확인한다. 잠금 시간이 지난 계정은 이때 해제한다.
     *
     * @throws CustomException 아직 잠겨 있으면 ACCOUNT_LOCKED (자동 해제 대상이면 남은 시간 안내 포함)
     */
    public void verifyLoginable(Member member) {
        if (member.isLoginable()) {
            return;
        }
        if (member.getLockedAt() == null) {
            throw new CustomException(ErrorCode.ACCOUNT_LOCKED);
        }

        LocalDateTime unlockAt = member.getLockedAt()
                .plusMinutes(systemConfigReader.getInt(SystemConfigKey.LOGIN_LOCK_MINUTES));
        Duration remaining = Duration.between(LocalDateTime.now(clock), unlockAt);
        if (remaining.isPositive()) {
            long minutes = remaining.plusSeconds(59).toMinutes();
            throw new CustomException(ErrorCode.ACCOUNT_LOCKED,
                    "로그인 실패 횟수를 초과하여 계정이 잠겼습니다. 약 %d분 후 다시 시도해 주세요.".formatted(minutes));
        }
        member.unlock();
    }

    public void recordFailure(Member member) {
        member.recordLoginFailure(
                systemConfigReader.getInt(SystemConfigKey.LOGIN_MAX_FAIL_COUNT), LocalDateTime.now(clock));
    }
}
