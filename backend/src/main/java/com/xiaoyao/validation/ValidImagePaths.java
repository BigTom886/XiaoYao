package com.xiaoyao.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 图片路径列表校验（tasks.md T077）
 *
 * 字段是逗号分隔的相对路径，如：
 *   /uploads/listings/2026-07-02/9f3a1b2c.jpg,/uploads/listings/2026-07-02/aa11bb22.png
 *
 * 为什么必须校验：
 *   这个字段原本是"客户端随便填什么就存什么"。于是可以填：
 *     - https://tracker.example.com/pixel.gif
 *       → 每个打开详情页的访客都会向这个第三方发一次请求，
 *         等于把用户 IP 和"他看过哪条信息"白送给外站
 *     - javascript:alert(document.cookie)
 *       → 目前前端用 el-image 渲染，还没事；但只要哪天有人改成 <a :href>，
 *         这就是一个存储型 XSS
 *   "只能是我们自己上传目录下的图片"这条约束，把上面的可能性一次性堵死。
 *
 * 校验规则：
 *   1. 每一段都必须以 /uploads/listings/ 开头
 *   2. 扩展名必须是 jpg / jpeg / png / webp（与 FileStorageService 白名单一致）
 *   3. 不允许 .. 路径穿越，也不允许 // 或反斜杠
 *   4. 最多 5 张（与上传接口的累计上限一致）
 */
@Documented
@Constraint(validatedBy = ImagePathsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidImagePaths
{

    String message() default "图片地址不合法：只能是本站上传的 jpg/png/webp 图片";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /**
     * 允许的最大图片数
     */
    int max() default 5;
}
