package com.xiaoyao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 修改密码请求 DTO
 *
 * 为什么必须要求原密码：
 *   只靠 Session 判断"这个人是谁"是不够的。用户可能忘了锁屏，
 *   或者把浏览器留在公共电脑上 —— 这时"改密码"就成了把账号彻底锁死的最佳手段。
 *   要求输入原密码，等于在会话之外再加一道身份确认。
 *
 * 新密码的复杂度规则与注册完全一致（见 RegisterRequest）：
 *   ≥8 位，且必须同时包含字母和数字。
 *   两处规则如果不一样，会出现"能注册不能改"这种荒唐情况。
 */
@Data
public class ChangePasswordRequest
{

    /**
     * 原密码（明文，只在传输中出现，服务端用 BCrypt 比对）
     */
    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    /**
     * 新密码
     */
    @NotBlank(message = "请输入新密码")
    @Pattern(
            regexp = "^(?=.*[a-zA-Z])(?=.*\\d).{8,}$",
            message = "新密码至少 8 位，且必须同时包含字母和数字"
    )
    private String newPassword;
}
