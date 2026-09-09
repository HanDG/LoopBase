package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.PlatformAdminGrant;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface PlatformAdminGrantMapper extends BaseMapper<PlatformAdminGrant> {

    /**
     * grant 域串行化锁（计划 T4：bootstrap 与停用共用）：事务首句取
     * pg_advisory_xact_lock——锁随事务提交/回滚自动释放，锁内「表空检查 + 写入」
     * 与「active 计数 + 停用」各自原子（§8 v7/v8）。
     * 返回值恒 1：pg_advisory_xact_lock 返回 void 列，MyBatis 无法把 void 映射为
     * 方法返回类型——count(*) 包裹后是可映射的 bigint（实测修正）。
     */
    @Select("SELECT count(*) FROM (SELECT pg_advisory_xact_lock(#{key})) locked")
    long advisoryXactLock(@Param("key") long key);
}
