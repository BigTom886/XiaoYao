package com.xiaoyao.loadtest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 列表接口压测（tasks.md T082）
 *
 * SLO：100 个并发用户下，GET /api/listings 的 p95 &lt; 200ms、p99 &lt; 500ms。
 *
 * 这个测试被打了 @Tag("loadtest")，默认的 mvn test 不会跑它
 * （pom.xml 里 surefire 的 excludedGroups 取的是属性 excluded.test.groups，默认值就是 loadtest），
 * 因为它要连真实的 MySQL、要造几万条数据，不适合每次提交都跑。
 *
 * 跑法：
 *   mvn -f backend/pom.xml test -Dtest=ListingsLoadTest -Dexcluded.test.groups=none
 *
 * 它连的是独立的 xiaoyao_loadtest 库，碰不到你的开发库，
 * 详见 LoadTestEnvInitializer 的说明。
 */
@Tag("loadtest")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// Initializer 要在容器 refresh 之前跑（那时数据源还没建），
// 所以挂在 @ContextConfiguration 上 —— SpringBootTest 的上下文加载器会认它
@ContextConfiguration(initializers = LoadTestEnvInitializer.class)
// 用 dev profile：真实 MySQL + 真实配置（而不是测试用的 H2 内存库）
@ActiveProfiles("dev")
class ListingsLoadTest
{

    private static final Logger log = LoggerFactory.getLogger(ListingsLoadTest.class);

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    /**
     * 主场景：默认列表（不筛选）
     *
     * 覆盖的 SQL 形状是 {@code WHERE status = 1 ORDER BY create_time DESC LIMIT ?}，
     * 走 idx_status_ct 索引，不应该出现 filesort。
     */
    @Test
    @DisplayName("压测：100 并发下列表接口 p95 < 200ms、p99 < 500ms")
    void listEndpointMeetsLatencySlo() throws Exception
    {
        LoadTestRunner.Result result = runScenario("/api/listings?page=1&size=20");

        assertEquals(0, result.errors(),
                "压测期间不允许有失败请求，样本：" + result.errorSamples());
        assertTrue(result.p95() < p95Budget(),
                String.format("p95 = %.1fms，超过预算 %.0fms", result.p95(), p95Budget()));
        assertTrue(result.p99() < p99Budget(),
                String.format("p99 = %.1fms，超过预算 %.0fms", result.p99(), p99Budget()));
    }

    /**
     * 带类型筛选的列表
     *
     * 走的是另一个索引（type, status, create_time），
     * 顺带验证"等值列在前、排序列在后"的索引设计确实没退化。
     */
    @Test
    @DisplayName("压测：100 并发下带筛选的列表接口 p95 < 200ms、p99 < 500ms")
    void filteredListEndpointMeetsLatencySlo() throws Exception
    {
        LoadTestRunner.Result result = runScenario("/api/listings?type=1&page=1&size=20");

        assertEquals(0, result.errors(),
                "压测期间不允许有失败请求，样本：" + result.errorSamples());
        assertTrue(result.p95() < p95Budget(),
                String.format("p95 = %.1fms，超过预算 %.0fms", result.p95(), p95Budget()));
        assertTrue(result.p99() < p99Budget(),
                String.format("p99 = %.1fms，超过预算 %.0fms", result.p99(), p99Budget()));
    }

    /**
     * 压测前的数据准备 + 压测执行
     */
    private LoadTestRunner.Result runScenario(String path) throws Exception
    {
        long seeded = LoadTestSeeder.ensureData(dataSource, listingCount(), userCount());
        log.info("压测数据就绪（本次新增 {} 条），开始压测 {}", seeded, path);

        return LoadTestRunner.run(
                "http://localhost:" + port,
                path,
                concurrency(),
                requestsPerUser(),
                thinkTimeMillis(),
                warmupRequests());
    }

    // ---- 可调参数：全部可以用 -Dxxx 覆盖，方便在不同机器上复现 ----

    /**
     * 压测数据条数
     *
     * 为什么要造这么多：
     *   只有几十条数据时，任何查询都是全表扫，测出来的延迟全是"数据太少"的假象。
     *   几万条才能看出索引有没有被用上、COUNT(*) 有多贵。
     */
    private static int listingCount()
    {
        return Integer.getInteger("loadtest.listings", 20000);
    }

    /**
     * 压测用的发布者数量
     *
     * 数量多，批量补齐昵称时 selectBatchIds 的入参集合才够大，
     * 才测得出"批量查询一次拉回 N 条"的真实开销。
     */
    private static int userCount()
    {
        return Integer.getInteger("loadtest.users", 500);
    }

    private static int concurrency()
    {
        return Integer.getInteger("loadtest.concurrency", 100);
    }

    private static int requestsPerUser()
    {
        return Integer.getInteger("loadtest.requests", 20);
    }

    /**
     * 用户两次请求之间的间隔（毫秒）
     *
     * 设成 50 是为了模拟真人翻页的节奏：
     *   - 有间隔，数据库才有机会处理别的请求，延迟分布更接近线上
     *   - 全速连发测的是"最大吞吐"，那对 SLO 意义不大
     */
    private static long thinkTimeMillis()
    {
        return Long.getLong("loadtest.think", 50L);
    }

    private static int warmupRequests()
    {
        return Integer.getInteger("loadtest.warmup", 50);
    }

    private static double p95Budget()
    {
        return Long.getLong("loadtest.p95.budget", 200L);
    }

    private static double p99Budget()
    {
        return Long.getLong("loadtest.p99.budget", 500L);
    }
}
