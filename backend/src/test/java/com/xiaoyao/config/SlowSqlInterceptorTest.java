package com.xiaoyao.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 慢 SQL 日志拦截器的测试（tasks.md T079）
 *
 * 分两层测：
 *   1. 单元层：SQL 归一化和阈值判断这类纯函数，直接调，不需要容器
 *   2. 装配层：确认拦截器真的被 Spring 装进了容器、阈值读的是配置里的值
 *
 * 为什么不测"真的产生一条慢 SQL 日志"：
 *   那需要让一条测试查询慢于阈值，只能靠造大数据或人为 sleep，
 *   前者拖慢测试、后者测的其实是 sleep 而不是拦截器。
 *   拦截逻辑本身三行：计时、比较、打日志 —— 容易看错的地方是签名对齐和 SQL 格式化，
 *   所以那两处才是测试重点。
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest
@ActiveProfiles("test")
class SlowSqlInterceptorTest
{

    @Autowired
    private SlowSqlInterceptor interceptor;

    @Test
    @DisplayName("拦截器已装配进 Spring 容器，阈值取自配置")
    void interceptorIsRegisteredWithConfiguredThreshold()
    {
        // 测试 profile 没有覆盖 sql.slow-threshold-ms，走基础配置的 500ms
        assertEquals(500L, interceptor.getThresholdMs(),
                "阈值应该读 application.yml 里的 sql.slow-threshold-ms");
    }

    @Test
    @DisplayName("多行 SQL 会被压成一行：日志一条一行，grep 才方便")
    void normalizeCollapsesWhitespace()
    {
        String sql = """
                SELECT id, title
                FROM   listing
                WHERE  status = 1
                """;

        String normalized = interceptor.normalize(sql);

        assertEquals("SELECT id, title FROM listing WHERE status = 1", normalized);
        assertTrue(!normalized.contains("\n"), "不应该残留换行");
    }

    @Test
    @DisplayName("超长 SQL 会被截断，避免 IN 列表把日志刷爆")
    void normalizeTruncatesVeryLongSql()
    {
        // 造一条 3000 字符的 SQL（远超 1000 字符上限）
        String longSql = "SELECT * FROM listing WHERE id IN ("
                + "1,".repeat(1500) + "1)";

        String normalized = interceptor.normalize(longSql);

        assertTrue(normalized.endsWith("...(已截断)"), "应该带上截断标记，让人知道日志不全");
        assertTrue(normalized.length() < longSql.length(), "截断后应该比原文短");
    }

    @Test
    @DisplayName("null SQL 不会抛 NPE（拦截器自身故障不能影响业务）")
    void normalizeHandlesNull()
    {
        assertEquals("", interceptor.normalize(null));
    }

    @Test
    @DisplayName("已经是一行的短 SQL 原样返回，不做无谓改动")
    void normalizeKeepsShortSqlIntact()
    {
        String sql = "SELECT COUNT(*) FROM category WHERE status = 1";
        assertEquals(sql, interceptor.normalize(sql));
    }
}
