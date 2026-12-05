package com.xiaoyao.enums;

/**
 * 列表排序方式
 *
 * 为什么用枚举而不是把排序字段当字符串直接拼进 SQL：
 *   排序字段一旦能被客户端自由指定，就是 SQL 注入的口子
 *   （`ORDER BY id; DROP TABLE listing`）。
 *   枚举是**白名单**：只有这里列出来的方式才认，其余一律 400。
 *
 * 每个枚举项对应一个硬编码的排序语句，用户输入永远到不了 SQL 字符串里。
 */
public enum ListingSort
{

    /** 默认：按发布时间倒序（最新的在前） */
    LATEST("latest"),

    /** 热度：按浏览量倒序（并列时按 id 倒序，保证分页稳定） */
    HOT("hot");

    /** 对外暴露的编码，出现在 API 契约和前端请求参数里 */
    private final String code;

    ListingSort(String code)
    {
        this.code = code;
    }

    public String getCode()
    {
        return code;
    }

    /**
     * 把客户端传来的排序参数解析成枚举
     *
     * @param raw 原始参数（null / 空串视为默认排序）
     * @return 对应的枚举值
     * @throws IllegalArgumentException 值不在白名单里时抛出，
     *         被 GlobalExceptionHandler 转成 code=400 的业务错误
     */
    public static ListingSort from(String raw)
    {
        // 没传参数就用默认排序，而不是报错 —— 前端不传 sort 是正常用法
        if (raw == null || raw.trim().isEmpty())
        {
            return LATEST;
        }
        String normalized = raw.trim();
        for (ListingSort sort : values())
        {
            if (sort.code.equalsIgnoreCase(normalized))
            {
                return sort;
            }
        }
        throw new IllegalArgumentException("不支持的排序方式：" + raw + "（可选 latest / hot）");
    }
}
