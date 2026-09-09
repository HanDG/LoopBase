package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.Session;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface SessionMapper extends BaseMapper<Session> {

    /**
     * 续期 CAS（规格 §8「触发的失效不可续」的构造性满足，计划 §6.3）：
     * 仅当当前仍有效（未撤销且未过期）时滑动延展；影响 0 行 = 会话已失效。
     */
    @Update("UPDATE session SET expires_at = #{newExpiresAt} "
            + "WHERE id = #{id} AND revoked = false AND expires_at > now()")
    int casExtend(@Param("id") Long id, @Param("newExpiresAt") OffsetDateTime newExpiresAt);
}
