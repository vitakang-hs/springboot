-- ============================================================
-- V8__add_account_auto_unlock.sql
-- 로그인 실패로 잠긴 계정의 자동 해제
--
-- locked_at: 로그인 실패로 잠긴 시각. 설정값 LOGIN_LOCK_MINUTES가 지나면 자동으로 풀린다.
--            status = 'LOCKED'인데 locked_at이 NULL이면 자동 해제 대상이 아니다 (DB에서 직접 잠근 계정).
-- ============================================================

ALTER TABLE member ADD COLUMN locked_at TIMESTAMP;

COMMENT ON COLUMN member.locked_at IS '로그인 실패로 잠긴 시각 (NULL이면 자동 해제 대상 아님)';

-- 이미 잠겨 있던 계정도 자동 해제 대상이 되도록 지금 잠긴 것으로 처리한다
UPDATE member SET locked_at = CURRENT_TIMESTAMP WHERE status = 'LOCKED';

INSERT INTO system_config_item (config_key, group_code, label, value, value_type, sort_order)
VALUES ('LOGIN_LOCK_MINUTES', 'LOGIN', '계정 잠금 시간(분)', '30', 'TEXT', 2);
