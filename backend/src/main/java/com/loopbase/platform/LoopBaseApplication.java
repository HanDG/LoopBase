package com.loopbase.platform;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 组合根（内核规格 §3：platform 是唯一可依赖全部层的启动与装配层）。
 * mapper 包随 T1 起落位 kernel.identity.mapper；T2 起 kernel/channel 落 Spring bean，
 * 组件扫描扩到 com.loopbase 全根（kernel 不反向依赖上层，墙不受影响）。
 */
@SpringBootApplication(scanBasePackages = "com.loopbase")
@MapperScan("com.loopbase.kernel.identity.mapper")
public class LoopBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoopBaseApplication.class, args);
    }
}
