package com.xiaoyao.devsetup;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 写入开发环境的演示数据
 *
 * 不参与默认的 mvn test —— 它会往真实 MySQL 里写数据，不该跟着每次提交跑。
 *
 * 跑法（在 backend 目录下）：
 *   mvn test -Dtest=DevDataSeedTest -Dexcluded.test.groups=none
 *
 * 可重复执行：每次都会先清掉上一轮的 demo_ 账号和他们的信息，再重建。
 * 不会碰你自己注册的账号。
 */
@Tag("devsetup")
class DevDataSeedTest
{

    private static final Logger log = LoggerFactory.getLogger(DevDataSeedTest.class);

    @Test
    @DisplayName("写入演示用户、分类和信息，并生成占位图")
    void seedDemoData() throws Exception
    {
        int inserted = DevDataSeeder.seed();

        assertTrue(inserted >= 30, "应该写入至少 30 条信息，实际 " + inserted);
        log.info("演示数据就绪。登录账号：demo_player01，密码：{}", DevDataSeeder.DEMO_PASSWORD);
    }

    @Test
    @DisplayName("重复执行不会产生重复数据")
    void seedIsIdempotent() throws Exception
    {
        int first = DevDataSeeder.seed();
        int second = DevDataSeeder.seed();

        // 每轮都先清后建，所以两次的条数必须一样
        assertEquals(first, second, "重复执行应该覆盖而不是累加");
    }
}
