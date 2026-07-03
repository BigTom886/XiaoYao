package com.xiaoyao.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分类增/改的请求 DTO（管理员用）
 *
 * 与 ListingRequest 的差异：
 *   - 没有 @NotNull(id) —— id 由 URL 路径传（更新）或数据库生成（新建）
 *   - status 也不放这里 —— v1 前端不暴露"禁用/启用"切换，删除走独立接口
 *
 * v1 阶段：新建和更新共用同一个 DTO
 */
@Data
public class CategoryRequest
{

    /**
     * 分类名称（数据库有唯一约束）
     */
    @NotBlank(message = "分类名称不能为空")
    @Size(min = 1, max = 32, message = "分类名称长度必须在 1-32 个字符之间")
    private String name;

    /**
     * 图标 URL 或类名（可选）
     */
    @Size(max = 128, message = "图标最多 128 个字符")
    private String icon;

    /**
     * 排序权重：数字越小越靠前
     * 不加 @NotNull —— 新建时留空，Service 层给个默认值 0
     */
    @Min(value = 0, message = "排序权重不能小于 0")
    @Max(value = 9999, message = "排序权重不能大于 9999")
    private Integer sortOrder;
}
