package com.xiaoyao.service;

import com.xiaoyao.exception.RateLimitExceededException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 请求频率限制（内存版）
 *
 * 用滑动窗口计数：每个 key 记一串"最近发生的时刻"，窗口外的先丢掉，再判断数量。
 * 相比固定窗口（每分钟清零一次），滑动窗口不会在窗口边界放行双倍流量 ——
 * 固定窗口下攻击者可以在 59 秒和 61 秒各打满一次，实际速率是配额的两倍。
 *
 * 为什么自己写而不用 Bucket4j / Sentinel：
 *   本项目只有"按用户 / 按 IP 记几次"这一种需求，一个 Deque 就够。
 *   引入限流框架要多一个依赖、多一套配置模型，收益不成正比。
 *
 * ⚠️ 已知限制：状态在 JVM 内存里。
 *   单实例部署没问题；一旦多实例（或上负载均衡），每个实例各算各的，
 *   实际配额会变成"单实例配额 × 实例数"。
 *   真要多实例部署，应换成 Redis 的 INCR + EXPIRE 或 Redis Cell。
 *   这条限制同样适用于"重启后计数清零"——重启期间被刷的请求不会被记住。
 */
@Slf4j
@Service
public class RateLimitService
{

    /** key -> 该 key 最近若干次命中的时间戳（毫秒），按时间升序 */
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /**
     * 累计调用次数，用来触发"顺手清理"。
     *
     * 不引入 @Scheduled 是因为那需要额外的线程池和 @EnableScheduling，
     * 而这个清理本身很轻 —— 每 1000 次请求扫一遍就够了。
     */
    private final AtomicLong callCounter = new AtomicLong();

    /** 多少次调用后做一次清理 */
    private static final long CLEANUP_INTERVAL = 1000;

    /**
     * 尝试获取一次配额
     *
     * @param key    限流维度，如 "login:admin"、"post:42"、"register:127.0.0.1"
     * @param limit  窗口内允许的次数
     * @param window 窗口长度
     * @return true 表示放行（已记账）；false 表示超限（未记账）
     */
    public boolean tryAcquire(String key, int limit, Duration window)
    {
        long now = System.currentTimeMillis();
        long cutoff = now - window.toMillis();

        Deque<Long> timestamps = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        // ArrayDeque 不是线程安全的：同一用户并发发请求时，不锁会丢计数或被 remove 砸出异常
        synchronized (timestamps)
        {
            // 丢掉窗口之外的记录
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff)
            {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit)
            {
                return false;
            }
            timestamps.addLast(now);
        }

        if (callCounter.incrementAndGet() % CLEANUP_INTERVAL == 0)
        {
            cleanup(cutoff);
        }
        return true;
    }

    /**
     * 尝试获取配额，超限直接抛 {@link RateLimitExceededException}
     *
     * 控制器里最常用的就是这个重载 —— 把"判断 + 抛异常"收成一句，
     * 免得每个调用点都写一遍 if。
     *
     * @param message 超限时给用户看的提示
     */
    public void acquireOrThrow(String key, int limit, Duration window, String message)
    {
        if (!tryAcquire(key, limit, window))
        {
            long retryAfter = Math.max(1, window.toSeconds());
            log.warn("触发限流: key={} limit={} window={}s", key, limit, window.toSeconds());
            throw new RateLimitExceededException(message, retryAfter);
        }
    }

    /**
     * 重置某个 key 的计数
     *
     * 用于"成功之后清空失败计数"：比如登录成功后清掉该账号的失败次数，
     * 这样正常用户偶尔手滑输错几次不会累积到被锁。
     */
    public void reset(String key)
    {
        hits.remove(key);
    }

    /**
     * 清掉已经没有记录的 key，避免 map 无限增长
     *
     * 每个被限流过的用户/IP 都会留一个空 Deque，长期运行会攒出几万个空对象。
     * 这里按"最后一条记录早于 cutoff"判断是否有价值保留 ——
     * 注意不同 key 的窗口长度不同，用调用方传进来的 cutoff 只是近似，
     * 多留一会儿不会出错（下次访问时会自己清空）。
     */
    private void cleanup(long cutoff)
    {
        int before = hits.size();
        hits.entrySet().removeIf(entry ->
        {
            Deque<Long> q = entry.getValue();
            synchronized (q)
            {
                return q.isEmpty() || q.peekLast() < cutoff;
            }
        });
        int removed = before - hits.size();
        if (removed > 0)
        {
            log.debug("限流计数器清理：移除 {} 个过期 key，剩余 {}", removed, hits.size());
        }
    }

    /**
     * 仅供测试：当前某个 key 记了多少次
     */
    int currentCount(String key)
    {
        Deque<Long> q = hits.get(key);
        if (q == null)
        {
            return 0;
        }
        synchronized (q)
        {
            return q.size();
        }
    }
}
