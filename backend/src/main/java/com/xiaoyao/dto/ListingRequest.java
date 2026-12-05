package com.xiaoyao.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.xiaoyao.validation.ValidContact;
import com.xiaoyao.validation.ValidImagePaths;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 创建/更新信息（售卖 or 求购）的请求 DTO
 *
 * 只暴露"用户可以填的"字段，不含： - id（新建时数据库生成；更新时通过 URL 路径参数传） - userId（从 Session 里拿当前登录用户）
 * - status（0-删除/1-正常/2-隐藏 全由服务端管理） - createTime / updateTime（MyBatis-Plus 自动填充）
 *
 * v1 阶段：创建和更新共用同一个 DTO；如果将来"编辑"和"创建"字段差异变大，再拆开
 */
@Data
public class ListingRequest
{

    /**
     * 信息类型：1-售卖, 2-求购
     */
    // @NotNull：字段值不能为 null（针对包装类型；对 String 应用 @NotBlank 更合适）
    @NotNull(message = "类型不能为空")
    // @Min / @Max：数值范围约束
    @Min(value = 1, message = "类型只能是 1（售卖）或 2（求购）") @Max(value = 2, message = "类型只能是 1（售卖）或 2（求购）")
    private Integer type;

    /**
     * 分类 ID
     */
    @NotNull(message = "请选择分类")
    // @Positive：数值必须大于 0
    @Positive(message = "分类 ID 必须是正整数")
    private Long categoryId;

    /**
     * 标题：简短概括
     */
    @NotBlank(message = "标题不能为空") @Size(min = 2, max = 50, message = "标题长度必须在 2-50 个字符之间")
    private String title;

    /**
     * 详细描述
     */
    @NotBlank(message = "描述不能为空") @Size(min = 5, max = 2000, message = "描述长度必须在 5-2000 个字符之间")
    private String description;

    /**
     * 价格（可选）：null 表示"面议" 售卖信息一般填价格；求购信息可以填"最高预算"，也允许留空
     */
    // @DecimalMin：数值下限约束（用于 BigDecimal / 浮点类型）
    // inclusive = true 表示允许等于该值
    @DecimalMin(value = "0.00", inclusive = true, message = "价格不能为负数")
    // @Digits：限定数值的整数部分和小数部分位数
    // integer=10 意味着整数部分最多 10 位（1 亿级）；fraction=2 意味着最多 2 位小数
    @Digits(integer = 10, fraction = 2, message = "价格格式不正确")
    private BigDecimal price;

    /**
     * 图片路径列表 存储格式：多张图片用逗号分隔（如 "/uploads/listings/a.jpg,/uploads/listings/b.jpg"） v1
     * 简化实现；将来数据规模上来后可以拆表存
     */
    @Size(max = 1000, message = "图片列表过长")
    // @ValidImagePaths：只允许本站 /uploads/listings/ 下的 jpg/png/webp，最多 5 张。
    // 不加这个的话，客户端可以把外链塞进来 —— 详情页一渲染，
    // 每个访客都会向第三方发请求，等于免费给人家送用户 IP 和浏览行为
    @ValidImagePaths
    private String images;

    /**
     * 联系方式：QQ / 微信 / 手机等 发布信息时必填（即使注册时选填了，也要在这里明确写清楚以便买家联系）
     */
    @NotBlank(message = "联系方式不能为空") @Size(min = 2, max = 100, message = "联系方式长度必须在 2-100 个字符之间")
    // @ValidContact：字符白名单，挡掉 HTML 特殊字符和控制字符。
    // 联系方式是唯一一个"用户输入、又会被原样展示给别人看"的字段，必须在这里收紧
    @ValidContact
    private String contact;

    // ——— 以下三个字段专用于"游戏账号"分类，其它分类留空即可 ———

    /**
     * 服务器名（如"华夏一区"）
     */
    @Size(max = 50, message = "服务器名最多 50 个字符")
    private String serverName;

    /**
     * 账号等级（数字，如 60）
     */
    @Min(value = 1, message = "账号等级不能小于 1") @Max(value = 999, message = "账号等级不能大于 999")
    private Integer accountLevel;

    /**
     * 角色名
     */
    @Size(max = 50, message = "角色名最多 50 个字符")
    private String characterName;
}
