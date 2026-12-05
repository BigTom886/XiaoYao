package com.xiaoyao.exception;

import com.xiaoyao.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器
 *
 * 拦截所有 Controller 抛出的异常，转换成统一的 Result 响应，
 * 避免原始异常堆栈直接暴露给前端用户（安全 + 用户体验）。
 */
// @Slf4j：Lombok 注解，自动生成名为 log 的日志对象
@Slf4j
// @RestControllerAdvice：Spring 注解，标识这是一个全局异常处理类，作用于所有 @RestController
@RestControllerAdvice
public class GlobalExceptionHandler
{

    /**
     * 处理参数校验失败（@Valid 注解验证不通过时抛出）
     * 例如：注册时用户名为空、密码不满足复杂度等
     */
    // @ExceptionHandler：Spring 注解，标识该方法用于处理指定类型的异常
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException e)
    {
        // 取第一个校验错误的字段名和提示信息
        String message = e.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .findFirst()
            .orElse("请求参数错误");
        return Result.error(400, message);
    }

    /**
     * 处理业务逻辑抛出的参数错误
     * 例如：Service 中 throw new IllegalArgumentException("用户名已存在")
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public Result<Void> handleIllegalArgument(IllegalArgumentException e)
    {
        return Result.error(400, e.getMessage());
    }

    /**
     * 处理权限不足异常（Spring Security 抛出）
     * 例如：普通用户访问 /api/admin/** 接口
     */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e)
    {
        return Result.error(403, "没有权限执行此操作");
    }

    /**
     * 处理路径变量 / 查询参数的类型转换失败
     * 例如：GET /api/listings/abc —— "abc" 转不成 Long
     *
     * 为什么必须单独处理？
     *   下面那个兜底的 Exception 处理器会把这种错误也接住，
     *   于是前端收到的是"系统繁忙，请稍后重试"，用户完全看不出是自己的 URL 写错了。
     *   实际上这是典型的客户端错误，应该明确回 400。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e)
    {
        return Result.error(400, "参数格式不正确：" + e.getName());
    }

    /**
     * 处理请求体解析失败
     * 例如：POST 时 JSON 写坏了、字段类型对不上
     * 同上，不能落到兜底处理器里变成"系统繁忙"
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadableBody(HttpMessageNotReadableException e)
    {
        log.warn("请求体解析失败: {}", e.getMessage());
        return Result.error(400, "请求数据格式不正确");
    }

    /**
     * 处理业务逻辑抛出的权限异常
     * 语义与 Spring 的 AccessDeniedException 一致，但 SecurityException 是 JDK 原生的，
     * Service 层用它不需要引入 Spring Security 依赖。
     * 典型场景：删除他人发布的信息、修改他人资料等 IDOR 越权尝试
     */
    @ExceptionHandler(SecurityException.class)
    public Result<Void> handleSecurity(SecurityException e)
    {
        return Result.error(403, e.getMessage());
    }

    /**
     * 处理频率超限
     *
     * 这个方法是全类里唯一返回 ResponseEntity 的 ——
     * 其它业务错误按项目约定走 HTTP 200 + body.code，
     * 但限流必须用真正的 429：
     *   - 前端、网关、监控都靠状态码识别"被限流了"，混进 200 里就淹没在业务错误中
     *   - 429 还会带 Retry-After 头，浏览器和 HTTP 客户端能据此自动退避
     */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Result<Void>> handleRateLimit(RateLimitExceededException e)
    {
        log.warn("请求被限流: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()))
                .body(Result.error(429, e.getMessage()));
    }

    /**
     * 处理静态资源不存在的情况
     *
     * 典型场景：访问 /uploads/listings/xxx.png 但文件已经不在磁盘上。
     *
     * 为什么必须单独处理：
     *   不处理的话它会落到下面的兜底分支，变成 HTTP 200 + code 500 "系统繁忙" ——
     *   浏览器拿到一段 JSON 而不是图片，&lt;img&gt; 只能显示破图，
     *   而"图片被删了"和"后端挂了"在页面上长得一模一样，根本没法排查。
     *
     * 这里回真正的 HTTP 404：语义正确，浏览器、监控、抓包工具都能一眼看懂。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException e)
    {
        log.warn("静态资源不存在: {}", e.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.error(404, "资源不存在"));
    }

    /**
     * 兜底：处理所有未被上面方法捕获的异常
     * 记录详细日志供开发排查，但只给前端返回友好提示（不暴露内部信息）
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e)
    {
        log.error("系统异常", e);
        return Result.error("系统繁忙，请稍后重试");
    }
}
