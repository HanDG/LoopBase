package com.loopbase.platform;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 组合根（内核规格 §3：platform 是唯一可依赖全部层的启动与装配层）。
 * mapper 包随 T1 起落位 kernel.identity.mapper。
 */
@SpringBootApplication
@MapperScan("com.loopbase.kernel.identity.mapper")
public class LoopBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoopBaseApplication.class, args);
    }
}
