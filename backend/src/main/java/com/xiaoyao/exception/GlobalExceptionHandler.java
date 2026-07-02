package com.xiaoyao.exception;

import com.xiaoyao.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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
