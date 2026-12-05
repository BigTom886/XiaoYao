package com.xiaoyao.exception;

/**
 * 请求频率超限
 *
 * 为什么要一个专门的异常类型，而不是复用 IllegalArgumentException：
 *   它的响应必须是 HTTP 429 而不是 200+code。
 *   限流是传输层语义（"别这么快"），用 429 才能让前端、网关、监控一眼识别；
 *   如果混进业务错误的 200 里，日志和告警都统计不出来。
 *
 * 兜底处理见 GlobalExceptionHandler#handleRateLimit。
 */
public class RateLimitExceededException extends RuntimeException
{

    /** 建议客户端等多久再重试（秒）。会写进响应体，前端可以据此提示 */
    private final long retryAfterSeconds;

    public RateLimitExceededException(String message, long retryAfterSeconds)
    {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds()
    {
        return retryAfterSeconds;
    }
}
