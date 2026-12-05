package com.xiaoyao.loadtest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 压测执行器
 *
 * 用 JDK 21 的虚拟线程开压：
 *   100 个并发用户，每个用户一个虚拟线程，各自串行地发若干次请求。
 *   虚拟线程创建成本几乎为零，正好适合"大量短连接"这种压测场景；
 *   换成平台线程的话，光是 100 个线程的调度抖动就会污染延迟数据。
 *
 * 为什么要自己写而不是直接用 JMeter/k6：
 *   本项目不引入额外依赖就能跑，CI 里一条 mvn 命令就能出报告；
 *   同时它跑在 Spring 进程内部，测的就是真实的嵌入式 Tomcat + Hikari，
 *   而不是隔着网络的一台服务器。
 *   k6 版本放在 specs/001-game-trading-marketplace/loadtest/listings.js，
 *   需要更贴近线上网络环境时用它。
 *
 * 延迟口径：
 *   统计的是客户端视角的端到端时间 —— 从发出请求到读完响应体。
 *   这比数据库耗时更贴近用户体感，也是 SLO 该关心的口径。
 */
final class LoadTestRunner
{

    private static final Logger log = LoggerFactory.getLogger(LoadTestRunner.class);

    private LoadTestRunner()
    {
    }

    /**
     * 压测结果
     */
    record Result(long total, long errors, double p50, double p90, double p95,
                 double p99, double max, double min, double avg, double throughputPerSec,
                 double errorRate, List<String> errorSamples)
    {
    }

    /**
     * 跑一轮压测
     *
     * @param baseUrl         服务地址，如 http://localhost:8080
     * @param path            请求路径
     * @param concurrency     并发用户数
     * @param requestsPerUser 每个用户发多少个请求
     * @param thinkTimeMillis 用户两次请求之间的思考时间（模拟翻页间隔）
     * @param warmupRequests  预热请求数，不计入统计（让 JIT 把热点代码编译掉）
     */
    static Result run(String baseUrl, String path, int concurrency, int requestsPerUser,
                      long thinkTimeMillis, int warmupRequests) throws Exception
    {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        // 预热：不计入统计
        for (int i = 0; i < warmupRequests; i++)
        {
            client.send(request, HttpResponse.BodyHandlers.ofString());
        }
        log.info("预热完成（{} 次），开始压测：并发 {} 用户，每人 {} 个请求",
                warmupRequests, concurrency, requestsPerUser);

        List<long[]> results = new ArrayList<>();
        AtomicInteger errors = new AtomicInteger();
        List<String> errorSamples = java.util.Collections.synchronizedList(new ArrayList<>());

        long start = System.nanoTime();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor())
        {
            // 起跑门：所有虚拟线程都就位了再一起放行，
            // 免得前几个线程把启动开销算进延迟
            CountDownLatch ready = new CountDownLatch(concurrency);
            CountDownLatch go = new CountDownLatch(1);

            List<Future<long[]>> futures = new ArrayList<>(concurrency);
            for (int i = 0; i < concurrency; i++)
            {
                futures.add(executor.submit(() -> {
                    long[] latencies = new long[requestsPerUser];
                    ready.countDown();
                    go.await();
                    for (int r = 0; r < requestsPerUser; r++)
                    {
                        long begin = System.nanoTime();
                        try
                        {
                            HttpResponse<String> response =
                                    client.send(request, HttpResponse.BodyHandlers.ofString());
                            long elapsed = System.nanoTime() - begin;
                            latencies[r] = elapsed;

                            if (response.statusCode() != 200 || !isBusinessSuccess(response.body()))
                            {
                                errors.incrementAndGet();
                                recordSample(errorSamples, "HTTP " + response.statusCode()
                                        + " body=" + abbreviate(response.body()));
                            }
                        }
                        catch (Exception e)
                        {
                            errors.incrementAndGet();
                            recordSample(errorSamples, e.getClass().getSimpleName() + ": " + e.getMessage());
                            latencies[r] = System.nanoTime() - begin;
                        }
                        if (thinkTimeMillis > 0)
                        {
                            Thread.sleep(thinkTimeMillis);
                        }
                    }
                    return latencies;
                }));
            }

            ready.await();
            go.countDown();

            for (Future<long[]> future : futures)
            {
                results.add(future.get());
            }
        }
        long elapsedNanos = System.nanoTime() - start;

        long[] all = Arrays.stream(results.toArray(new long[0][]))
                .flatMapToLong(Arrays::stream)
                .sorted()
                .toArray();

        long total = all.length;
        double elapsedSeconds = elapsedNanos / 1_000_000_000.0;
        double throughput = total / elapsedSeconds;
        double errorRate = total == 0 ? 0 : (double) errors.get() / total;

        Result result = new Result(
                total,
                errors.get(),
                percentile(all, 50),
                percentile(all, 90),
                percentile(all, 95),
                percentile(all, 99),
                total == 0 ? 0 : all[(int) total - 1] / 1_000_000.0,
                total == 0 ? 0 : all[0] / 1_000_000.0,
                average(all),
                throughput,
                errorRate,
                List.copyOf(errorSamples));

        printReport(path, concurrency, requestsPerUser, result);
        return result;
    }

    /**
     * 业务是否成功：HTTP 200 且返回体里的 code 是 200
     *
     * 项目约定是业务错误也返回 HTTP 200，靠 body 里的 code 区分，
     * 所以只看 HTTP 状态码会把"业务失败"当成"成功"。
     *
     * 用正则而不是字符串包含，是为了容忍 Jackson 开了缩进输出时
     * 出现的 "\"code\" : 200" 这种带空格的写法。
     */
    private static final java.util.regex.Pattern BUSINESS_OK =
            java.util.regex.Pattern.compile("\"code\"\\s*:\\s*200");

    private static boolean isBusinessSuccess(String body)
    {
        return body != null && BUSINESS_OK.matcher(body).find();
    }

    private static void recordSample(List<String> samples, String message)
    {
        if (samples.size() < 10)
        {
            samples.add(message);
        }
    }

    private static String abbreviate(String text)
    {
        if (text == null)
        {
            return "null";
        }
        return text.length() <= 200 ? text : text.substring(0, 200) + "...";
    }

    /**
     * 取第 p 百分位（毫秒）
     */
    static double percentile(long[] sorted, int p)
    {
        if (sorted.length == 0)
        {
            return 0;
        }
        int index = (int) Math.ceil(p / 100.0 * sorted.length) - 1;
        index = Math.max(0, Math.min(index, sorted.length - 1));
        return sorted[index] / 1_000_000.0;
    }

    private static double average(long[] values)
    {
        if (values.length == 0)
        {
            return 0;
        }
        long sum = 0;
        for (long v : values)
        {
            sum += v;
        }
        return sum / (double) values.length / 1_000_000.0;
    }

    private static void printReport(String path, int concurrency, int requestsPerUser, Result r)
    {
        log.info("""

                ==================== 压测报告 ====================
                请求路径      : {}
                并发用户      : {} 人 × {} 个请求 = {} 个请求
                错误数        : {} (错误率 {}%)
                吞吐量        : {} req/s
                延迟 min      : {} ms
                延迟 avg      : {} ms
                延迟 p50      : {} ms
                延迟 p90      : {} ms
                延迟 p95      : {} ms
                延迟 p99      : {} ms
                延迟 max      : {} ms
                ==================================================
                """,
                path, concurrency, requestsPerUser, r.total(),
                r.errors(), String.format("%.2f", r.errorRate() * 100),
                String.format("%.1f", r.throughputPerSec()),
                String.format("%.1f", r.min()),
                String.format("%.1f", r.avg()),
                String.format("%.1f", r.p50()),
                String.format("%.1f", r.p90()),
                String.format("%.1f", r.p95()),
                String.format("%.1f", r.p99()),
                String.format("%.1f", r.max()));
    }
}
