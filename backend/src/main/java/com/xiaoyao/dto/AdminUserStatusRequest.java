package com.xiaoyao.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 管理员启用/禁用用户的请求体
 *
 * 用 DTO 而不是 @RequestParam：
 *   - 状态值有明确的取值范围（只能是 0 或 1），交给 Bean Validation 一条注解就能挡住
 *   - 非法值会由 GlobalExceptionHandler 统一转成 code=400，前端不用各写一套判断
 */
@Data
public class AdminUserStatusRequest
{

    /**
     * 目标状态：0-禁用，1-正常
     * 注意与 listing 的 status（0-已删除 / 1-正常 / 2-已隐藏）区分
     */
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能是 0（禁用）或 1（正常）")
    @Max(value = 1, message = "状态只能是 0（禁用）或 1（正常）")
    private Integer status;
}
