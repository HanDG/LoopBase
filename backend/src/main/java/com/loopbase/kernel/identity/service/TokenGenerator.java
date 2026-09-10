package com.loopbase.kernel.identity.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

/**
 * 会话令牌生成与哈希（计划 §6.3）：Bearer 明文 token 仅签发时一次性返回，
 * 服务端只存 SHA-256 哈希（session.token_hash，uk_session_token_hash 定位）。
 */
@Component
public class TokenGenerator {

    private final SecureRandom random = new SecureRandom();

    /** 生成 256 位随机 token（Base64URL 无填充）。 */
    public String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 生成 6 位数字确认码（§8a：等概率 0–999999，含前导零；明文仅发起响应返回一次）。 */
    public String newConfirmCode() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    /** SHA-256 hex（64 字符，与 session.token_hash varchar(64) 对齐）。 */
    public String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16))
                        .append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
