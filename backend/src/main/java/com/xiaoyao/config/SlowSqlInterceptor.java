package com.xiaoyao.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;


/**
 * 慢 SQL 日志拦截器（tasks.md T079）
 *
 * 干了什么：
 *   拦下每一条 SQL 的执行，计时；超过阈值的打一条 WARN，带上耗时可读的 SQL 和参数。
 *
 * 为什么需要它：
 *   分页数据量小的时候一切正常，等线上数据涨到几十万行，
 *   某条查询悄悄退化成全表扫，接口就慢慢变慢了 —— 而且没人知道是哪条。
 *   慢 SQL 日志把"变慢"这件事在发生的那一刻就喊出来，
 *   配合 EXPLAIN 就能定位到是哪个索引没生效。
 *
 * 阈值定多少：
 *   默认 500ms。低于这个数的查询即使慢，对用户也基本无感；
 *   而真正卡住接口的查询通常是几百毫秒到几秒，500ms 是个能提前预警的线。
 *   可用 sql.slow-threshold-ms 调整。
 *
 * 为什么不直接开 MySQL 的 slow_query_log：
 *   那个需要改数据库配置、还要有文件读取权限，本地和测试环境往往都不方便；
 *   而且它记的是服务端耗时，看不到是哪条业务 SQL（只有格式化后的语句）。
 *   这里记的是应用侧耗时，并且带着 Mapper 方法名，定位更直接。
 *   生产环境两者可以一起开：慢 SQL 日志负责告警，MySQL 慢日志负责兜底。
 */
@Slf4j
// @Intercepts / @Signature：MyBatis 插件机制。声明要拦截 Executor 的哪些方法，
// 以及参数签名必须一字不差地对上，否则插件不会被注册
@Intercepts({
        // 4 参数版 query 是普通语句（含 selectList / selectPage）的必经之路
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
        // 6 参数版 query：CachingExecutor 走二级缓存时会调这个重载，不拦就漏了
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class,
                        CacheKey.class, BoundSql.class}),
        // update 覆盖 insert / update / delete
        @Signature(type = Executor.class, method = "update",
                args = {MappedStatement.class, Object.class})
})
// @Component：注册成 Bean 后，Spring Boot 的 MyBatis 自动配置会把它自动塞进 SqlSessionFactory，
// 不需要再手动配置
@Component
public class SlowSqlInterceptor implements Interceptor
{

    /**
     * 慢 SQL 阈值（毫秒）
     */
    private final long thresholdMs;

    /**
     * 日志里 SQL 的最大长度
     *
     * 有的 SQL 带 IN 列表，参数多了会写满整个屏幕，
     * 截断后既能看出查询形状，又不会把日志刷爆。
     */
    private static final int MAX_SQL_LENGTH = 1000;

    public SlowSqlInterceptor(@Value("${sql.slow-threshold-ms:500}") long thresholdMs)
    {
        this.thresholdMs = thresholdMs;
        log.info("慢 SQL 日志已启用，阈值 {} ms", thresholdMs);
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable
    {
        long start = System.nanoTime();
        try
        {
            return invocation.proceed();
        }
        finally
        {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            if (elapsedMs >= thresholdMs)
            {
                logSlowSql(invocation.getArgs(), elapsedMs);
            }
        }
    }

    /**
     * 打印慢 SQL
     *
     * 用 finally 里的调用而不是 try 之后：语句抛异常时同样要看它是不是慢，
     * 超时导致的异常恰恰是最需要这条日志的。
     */
    private void logSlowSql(Object[] args, long elapsedMs)
    {
        try
        {
            MappedStatement ms = (MappedStatement) args[0];
            Object parameter = args[1];

            // args[5] 是 6 参数版 query 才有的 BoundSql，复用它可以避免重建（重建要解析动态 SQL）
            BoundSql boundSql = args.length == 6
                    ? (BoundSql) args[5]
                    : ms.getBoundSql(parameter);

            log.warn("慢 SQL 耗时 {} ms | {} | SQL: {} | 参数: {}",
                    elapsedMs,
                    ms.getId(),
                    abbreviate(boundSql.getSql()),
                    parameter);
        }
        catch (Exception e)
        {
            // 记录慢 SQL 本身不能影响业务
            log.warn("慢 SQL 耗时 {} ms，但拼装日志失败: {}", elapsedMs, e.getMessage());
        }
    }

    /**
     * 把多行 SQL 压成一行并截断
     *
     * SQL 里通常带换行和大量缩进，直接打印会让一条日志占十几行，
     * grep 起来很痛苦。
     */
    private String abbreviate(String sql)
    {
        if (sql == null)
        {
            return "";
        }
        String oneLine = sql.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= MAX_SQL_LENGTH
                ? oneLine
                : oneLine.substring(0, MAX_SQL_LENGTH) + "...(已截断)";
    }

    /**
     * 包装目标对象
     *
     * MyBatis 插件的标准写法：返回一个把当前插件挂上去的代理，
     * 真正的执行还是交给下面的 target（这里不需要替换任何行为）。
     */
    @Override
    public Object plugin(Object target)
    {
        return Interceptor.super.plugin(target);
    }

    /**
     * 暴露给 MyBatis 的配置项
     *
     * 直接把 thresholdMs 传下去，MyBatis 会在初始化时校验插件配置。
     */
    @Override
    public void setProperties(java.util.Properties properties)
    {
        properties.setProperty("thresholdMs", String.valueOf(thresholdMs));
    }

    /**
     * 仅供测试：暴露阈值，方便断言"阈值配对了没有"
     */
    long getThresholdMs()
    {
        return thresholdMs;
    }

    /**
     * 供测试使用：把 SQL 压缩/截断的逻辑单独暴露出来
     */
    String normalize(String sql)
    {
        return abbreviate(sql);
    }
}
