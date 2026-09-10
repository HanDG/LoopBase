package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.LoginConfirmation;

/** login_confirmation 表 Mapper（T6 §8a；状态迁移全部走条件 UPDATE 承载 CAS 语义）。 */
public interface LoginConfirmationMapper extends BaseMapper<LoginConfirmation> {
}
