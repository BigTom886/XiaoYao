package com.xiaoyao.dto;

import com.xiaoyao.validation.ValidContact;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求 DTO（Data Transfer Object，数据传输对象）
 *
 * 为什么不直接用 Entity（User）作为入参？
 *   - Entity 是数据库字段的镜像，包含 id、createTime、role 等不该由客户端填的字段
 *   - DTO 只暴露业务需要的字段，避免"过度绑定"（Mass Assignment）安全漏洞
 *   - Controller 层用 DTO，Service 内部再把 DTO 映射为 Entity
 *
 * 密码复杂度规则（正则解读）：
 *   ^(?=.*[a-zA-Z])(?=.*\d).{8,}$
 *     ^ 和 $           —— 匹配开头/结尾
 *     (?=.*[a-zA-Z])   —— "正向先行断言"：整串里至少要有一个字母
 *     (?=.*\d)         —— 至少要有一个数字
 *     .{8,}            —— 总长度 ≥ 8 个字符
 */
// @Data：Lombok 注解，自动生成 getter/setter/toString/equals/hashCode
@Data
public class RegisterRequest
{

    /**
     * 用户名
     * 允许字母、数字、下划线；3-20 位
     */
    // @NotBlank：Jakarta Bean Validation 注解，字符串必须非 null 且去空格后长度 > 0
    // 会自动检查 null / "" / "   " 三种情况都视为不合法
    @NotBlank(message = "用户名不能为空")
    // @Size：约束字符串/集合长度范围（min/max），只对已经非 null 的值生效
    @Size(min = 3, max = 20, message = "用户名长度必须在 3-20 个字符之间")
    // @Pattern：约束字符串必须匹配正则表达式
    // 这里限制只能是字母/数字/下划线，避免特殊字符导致的注入或 URL 兼容问题
    @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
    private String username;

    /**
     * 登录密码
     * 强度要求：≥8 位、至少 1 个字母 + 1 个数字
     * 前端会做一次相同的校验以提升体验，但服务端这份是"必须过"的最后防线
     */
    @NotBlank(message = "密码不能为空")
    @Pattern(
        regexp = "^(?=.*[a-zA-Z])(?=.*\\d).{8,}$",
        message = "密码至少 8 位，且必须同时包含字母和数字"
    )
    private String password;

    /**
     * 昵称（可选）：展示名，不参与登录
     */
    @Size(max = 20, message = "昵称最多 20 个字符")
    private String nickname;

    /**
     * 联系方式（QQ/微信/手机等）
     * v1 只做长度校验，不强制格式（允许各种自定义写法）
     */
    @Size(max = 50, message = "联系方式最多 50 个字符")
    // @ValidContact：同样的字符白名单。注册时填的联系方式会回填进"发布信息"表单，
    // 最终展示在详情页上，所以注册这边也得挡一次 ——
    // 只在发布接口上校验的话，注册留的"坏联系方式"仍然会漏到页面上
    @ValidContact
    private String contact;
}
