package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.Identity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface IdentityMapper extends BaseMapper<Identity> {

    /**
     * 建档插入（计划 T3）：并发同号冲突不成为错误——ON CONFLICT DO NOTHING 对一切唯一约束
     * 生效（含 uk_identity_phone_active 部分唯一索引），返回 0 行 = 对端事务已建档。
     * PG 事务内语句一旦出错即中止（须 savepoint 才能捕获后继续），让冲突绕过错误路径，
     * 调用方才能在同一事务内重查并入（{@code IdentityService.locateOrCreateByPhone}）。
     * created_at 走列默认 now()。
     */
    @Insert("INSERT INTO identity (phone, status) VALUES (#{phone}, 'ACTIVE') ON CONFLICT DO NOTHING")
    int insertActiveIgnoreConflict(@Param("phone") String phone);

    /**
     * 行锁取状态（计划 T5 身份行锁协议 v3.1）：SELECT … FOR UPDATE——绑定事务锁 identity 行，
     * 锁内重验 status（防 T15 合并交错）。返回 String 而非枚举：身份不存在时返回 null
     * （合并删行语义，v3.1），枚举映射对 null 不友好。
     */
    @Select("SELECT status FROM identity WHERE id = #{id} FOR UPDATE")
    String lockStatusById(@Param("id") long id);
}
