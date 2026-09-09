package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台身份服务（计划 T3 / 身份规格 §2 第二层）：手机号定位与建档，供绑定流（T5）与
 * 登录分类（T6+）调用。
 *
 * <p>定位口径与 uk_identity_phone_active 同口径（{@code status <> 'MERGED'}）：已合并身份的
 * 手机号已随合并释放、不参与定位，该号再次出现 = 新建身份（§4a v16）。
 * 同号并发建档由该部分唯一索引承载——冲突不成为错误（ON CONFLICT DO NOTHING），
 * 同一事务内重查并入既有身份，不向调用方泄露冲突（计划 T3 事务边界）。
 */
@Service
public class IdentityService {

    private final IdentityMapper identityMapper;

    public IdentityService(IdentityMapper identityMapper) {
        this.identityMapper = identityMapper;
    }

    /** 按手机号定位非「已合并」身份；已合并号码返回 empty（该号将新建身份）。 */
    public Optional<Identity> locateActiveByPhone(String phone) {
        return Optional.ofNullable(identityMapper.selectOne(Wrappers.<Identity>lambdaQuery()
                .eq(Identity::getPhone, phone)
                .ne(Identity::getStatus, IdentityStatus.MERGED)));
    }

    /**
     * 按手机号定位，不存在则建档（ACTIVE）。并发同号至多一笔插入成行（部分唯一索引），
     * 冲突笔插入 0 行后同事务重查，返回同一身份。
     */
    @Transactional
    public Identity locateOrCreateByPhone(String phone) {
        Identity existing = locateActiveByPhone(phone).orElse(null);
        if (existing != null) {
            return existing;
        }
        identityMapper.insertActiveIgnoreConflict(phone);
        return locateActiveByPhone(phone)
                .orElseThrow(() -> new IllegalStateException("身份建档后不可见: " + phone));
    }
}
