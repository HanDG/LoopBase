-- M1 修复（Astra 里程碑复审 P1）：确认尝试与发起它的受限会话持久绑定。
-- login_confirmation.restricted_session_id 指向发起事务内同签的受限平台会话行；
-- complete 只接受该 confirmation 绑定的会话（身份级归属之外的第二因子）。
-- 可空：存量行 NULL = 未绑定（服务层按不匹配拒绝，fail-closed）；不回填、不 NOT NULL
-- ——绑定是修复后新签尝试的语义，旧行不因迁移获得绑定。
ALTER TABLE login_confirmation ADD COLUMN restricted_session_id bigint REFERENCES session (id);
