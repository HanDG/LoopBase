-- ----------------------------------------------------------------------------
-- v2（T6 Sol 复审修复 / §8a v10）：session 会话 openid 载体
-- ----------------------------------------------------------------------------
-- 规格 §8a v10：确认端点「服务端由该会话 openid 解析 active wechat_credential」——
-- 凭证等值校验的解析入口是**会话的 openid**，不是「身份当前 active 凭证」：
-- 换绑后旧凭证签发的小程序会话（凭证已 UNBOUND，会话本身仍有效）不得确认
-- 冻结到新凭证的事务。openid 由服务端 code2session 置换并随签发冻结在会话行
-- （不信任客户端提交的 openid，计划 Architecture 节）；仅 MINIAPP 通道会话携带，
-- PC 通道会话为 null。无唯一约束（查询路径按 id 定位）。

ALTER TABLE session ADD COLUMN openid varchar(64);

COMMENT ON COLUMN session.openid IS
    'MINIAPP 通道会话签发时冻结的 openid（服务端 code2session 置换；PC 会话为 null）——§8a v10 confirm/reject 由会话 openid 解析凭证的载体';
