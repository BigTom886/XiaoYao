package com.xiaoyao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 管理员重置用户密码的请求体
 *
 * 与 ChangePasswordRequest 的区别：
 *   - 不要求原密码 —— 这个接口的使用场景就是"用户忘了密码，管理员代为重置"
 *   - 不要求确认密码 —— 确认字段只用于防手滑，属于前端职责
 *
 * 复杂度规则与注册/改密码完全一致，避免出现"能注册不能重置"的割裂。
 */
@Data
public class AdminResetPasswordRequest
{

    @NotBlank(message = "请输入新密码")
    @Pattern(
            regexp = "^(?=.*[a-zA-Z])(?=.*\\d).{8,}$",
            message = "新密码至少 8 位，且必须同时包含字母和数字"
    )
    private String newPassword;
}
