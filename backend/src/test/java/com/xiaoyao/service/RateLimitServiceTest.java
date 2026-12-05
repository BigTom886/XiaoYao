package com.xiaoyao.service;

import com.xiaoyao.exception.RateLimitExceededException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 限流器单元测试
 *
 * 这是个纯内存组件，不需要 Spring 容器，直接 new 出来测。
 * 重点验证三件事：配额用完会拒、不同 key 互不影响、成功后 reset 能把额度还回去。
 */
class RateLimitServiceTest
{

    private final RateLimitService limiter = new RateLimitService();

    @Test
    @DisplayName("配额内放行，超出后拒绝")
    void allowsWithinLimitThenRejects()
    {
        String key = "test:basic";
        Duration window = Duration.ofMinutes(1);

        for (int i = 0; i < 3; i++)
        {
            assertTrue(limiter.tryAcquire(key, 3, window), "第 " + (i + 1) + " 次应该放行");
        }

        assertFalse(limiter.tryAcquire(key, 3, window), "第 4 次应该被拒");
        // 被拒的请求不记账，否则一直重试会让窗口越滚越长
        assertEquals(3, limiter.currentCount(key));
    }

    @Test
    @DisplayName("不同 key 各自计数，互不影响")
    void keysAreIndependent()
    {
        Duration window = Duration.ofMinutes(1);

        limiter.tryAcquire("user:1", 1, window);
        limiter.tryAcquire("user:2", 1, window);

        // user:1 已经用满
        assertFalse(limiter.tryAcquire("user:1", 1, window));
        // user:2 也用满了
        assertFalse(limiter.tryAcquire("user:2", 1, window));
        // 但 user:3 是全新的
        assertTrue(limiter.tryAcquire("user:3", 1, window));
    }

    @Test
    @DisplayName("窗口过期后重新放行")
    void windowExpires()
    throws InterruptedException
    {
        String key = "test:window";
        // 用 200ms 的窗口，避免测试真的等一分钟
        Duration window = Duration.ofMillis(200);

        assertTrue(limiter.tryAcquire(key, 1, window));
        assertFalse(limiter.tryAcquire(key, 1, window), "窗口内第二次应被拒");

        Thread.sleep(260);

        assertTrue(limiter.tryAcquire(key, 1, window), "窗口滑动过去后应该重新放行");
    }

    @Test
    @DisplayName("reset 之后额度恢复（登录成功后清空失败计数的场景）")
    void resetRestoresQuota()
    {
        String key = "login:someone";
        Duration window = Duration.ofMinutes(10);

        // limit=2 表示"两次内放行"，第三次才是超限
        assertTrue(limiter.tryAcquire(key, 2, window), "第 1 次应放行");
        assertTrue(limiter.tryAcquire(key, 2, window), "第 2 次应放行");
        assertFalse(limiter.tryAcquire(key, 2, window), "第 3 次应被拒");

        limiter.reset(key);

        assertTrue(limiter.tryAcquire(key, 2, window), "reset 之后应该能再用");
    }

    @Test
    @DisplayName("acquireOrThrow：超限时抛 RateLimitExceededException，并带上重试秒数")
    void acquireOrThrowRaises()
    {
        String key = "test:throw";
        Duration window = Duration.ofMinutes(5);

        assertDoesNotThrow(() -> limiter.acquireOrThrow(key, 1, window, "太频繁了"));

        RateLimitExceededException e = assertThrows(RateLimitExceededException.class,
                () -> limiter.acquireOrThrow(key, 1, window, "太频繁了"));

        assertEquals("太频繁了", e.getMessage());
        assertEquals(300, e.getRetryAfterSeconds(), "应告诉客户端等多久（窗口长度）");
    }

    @Test
    @DisplayName("并发调用不会超发（ArrayDeque 不是线程安全的，必须加锁）")
    void concurrentCallsDoNotExceedLimit()
    throws InterruptedException
    {
        String key = "test:concurrent";
        int limit = 50;
        int threads = 20;
        int perThread = 10;

        var successes = new java.util.concurrent.atomic.AtomicInteger();
        Thread[] workers = new Thread[threads];
        for (int t = 0; t < threads; t++)
        {
            workers[t] = new Thread(() ->
            {
                for (int i = 0; i < perThread; i++)
                {
                    if (limiter.tryAcquire(key, limit, Duration.ofMinutes(1)))
                    {
                        successes.incrementAndGet();
                    }
                }
            });
            workers[t].start();
        }
        for (Thread w : workers)
        {
            w.join();
        }

        // 200 次并发尝试，只应该有 50 次成功
        assertEquals(limit, successes.get(),
                "总放行数必须精确等于配额，多了说明有竞态");
    }
}
