package com.xiaoyao.vo;

import lombok.Data;

/**
 * 统一 API 响应包装类
 *
 * 所有 Controller 返回的 JSON 都套一层 {code, message, data} 结构，
 * 前端根据 code 判断成功/失败，从 data 里取业务数据。
 *
 * 泛型 <T>：允许 data 字段是任意类型（如 User、List<Listing>、null 等）
 */
// @Data：Lombok 注解，自动生成 getter/setter/toString/equals/hashCode 方法
@Data
public class Result<T>
{

    // 状态码：200-成功, 400-参数错误, 401-未登录, 403-无权限, 404-未找到, 500-系统错误
    private Integer code;

    // 提示信息（前端可直接展示给用户）
    private String message;

    // 业务数据（成功时携带，失败时为 null）
    private T data;

    /**
     * 成功响应（携带数据）
     */
    public static <T> Result<T> success(T data)
    {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage("success");
        result.setData(data);
        return result;
    }

    /**
     * 成功响应（携带数据 + 自定义提示消息）
     */
    public static <T> Result<T> success(String message, T data)
    {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage(message);
        result.setData(data);
        return result;
    }

    /**
     * 成功响应（无数据，如删除、更新操作）
     */
    public static <T> Result<T> success()
    {
        return success(null);
    }

    /**
     * 错误响应（默认 500 系统错误）
     */
    public static <T> Result<T> error(String message)
    {
        Result<T> result = new Result<>();
        result.setCode(500);
        result.setMessage(message);
        return result;
    }

    /**
     * 错误响应（自定义状态码）
     */
    public static <T> Result<T> error(Integer code, String message)
    {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }
}
