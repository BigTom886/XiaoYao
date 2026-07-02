package com.xiaoyao.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 登录请求 DTO
 *
 * 登录时只需要拿用户名 + 密码，不需要复杂度校验（那是注册的事）
 * 但仍然要求非空，避免空串直接查库
 */
@Data
public class LoginRequest
{

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
