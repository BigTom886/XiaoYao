package com.xiaoyao.devsetup;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 开发库初始化（一次性的建库 + 导表）
 *
 * 不参与默认的 mvn test —— 它会在真实 MySQL 上建库、并且会因为
 * schema.sql 里的 DROP TABLE 清空已有数据，绝不能跟着每次提交跑。
 *
 * 跑法（在 backend 目录下）：
 *   mvn test -Dtest=DevDatabaseSetupTest -Dexcluded.test.groups=none
 *
 * ⚠️ 只适合"库还不存在"的首次初始化；已经在用的库请改用增量迁移脚本。
 */
@Tag("devsetup")
class DevDatabaseSetupTest
{

    private static final Logger log = LoggerFactory.getLogger(DevDatabaseSetupTest.class);

    @Test
    @DisplayName("按 application-dev.yml 建库并导入 schema.sql / data.sql")
    void bootstrapDevDatabase() throws Exception
    {
        DevDatabaseBootstrap.bootstrapFromDevProfile();

        // 校验结果：初始数据脚本会写入 4 个分类和 1 个管理员
        long categories = DevDatabaseBootstrap.countRows("category");
        long users = DevDatabaseBootstrap.countRows("sys_user");
        log.info("初始化后：category={} 条, sys_user={} 条", categories, users);

        assertTrue(categories >= 4, "初始分类应该至少有 4 个，实际 " + categories);
        assertTrue(users >= 1, "管理员账号应该存在，实际 " + users);

        // listing 表建出来就行，初始没有数据
        assertEquals(0L, DevDatabaseBootstrap.countRows("listing"));
    }
}
