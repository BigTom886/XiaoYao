package com.xiaoyao.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 信息详情视图对象
 *
 * 为什么详情接口不用 Entity 而要单独定义 VO？
 *   1. Entity 的 images 是逗号分隔的字符串（存储格式），前端展示需要的是数组
 *   2. 详情页要展示"分类名"和"发布者昵称"，这两个字段在 listing 表里查不到，需要 JOIN
 *      user / category 表——直接把关联字段塞进 Entity 会污染领域模型
 *   3. Entity 直接序列化会把 userId、status 之类的内部字段暴露给前端（虽然无大碍，
 *      但契约里定义的字段更清晰，前端也有类型可依）
 *
 * 字段命名与 contracts/api.md 中 GET /api/listings/{id} 的响应保持一致。
 */
@Data
public class ListingDetailVO
{

    /** 信息 ID */
    private Long id;

    /** 类型：1-售卖, 2-求购 */
    private Integer type;

    /** 分类 ID */
    private Long categoryId;

    /** 分类名称（关联 category 表得到，如"宠物装备"） */
    private String categoryName;

    /** 标题 */
    private String title;

    /** 详细描述 */
    private String description;

    /** 价格 / 预算；null 表示面议 */
    private BigDecimal price;

    /** 图片 URL 列表；由存储用的逗号分隔字符串解析而来，空列表表示没有图片 */
    private List<String> images;

    /** 联系方式 */
    private String contact;

    /** 服务器名（仅"游戏账号"类信息有） */
    private String serverName;

    /** 账号等级（仅"游戏账号"类信息有） */
    private Integer accountLevel;

    /** 角色名（仅"游戏账号"类信息有） */
    private String characterName;

    /** 发布者 ID */
    private Long userId;

    /** 状态：0-已删除, 1-正常, 2-已隐藏, 3-已售出 */
    private Integer status;

    /** 售出时间；null 表示仍在售 */
    private LocalDateTime soldTime;

    /** 发布者昵称（关联 sys_user 表得到；昵称为空时回退为用户名） */
    private String userNickname;

    /** 发布者注册时间（关联 sys_user 表得到；用于详情页展示"注册于 X"） */
    private LocalDateTime userCreateTime;

    /**
     * 浏览量：每次打开详情页 +1
     *
     * 不会是 null —— 还没被访问过的信息统一按 0 返回。
     */
    private Integer viewCount;

    /**
     * 收藏数：这条信息被收藏的总次数（所有人的收藏都算）
     */
    private Integer favoriteCount;

    /**
     * 当前登录用户是否已收藏
     *
     * 三态语义（靠 @JsonInclude(NON_NULL) 区分）：
     *   null  → 键不出现 → 未登录（无从判断）
     *   false → 键存在且为 false → 已登录，但没收藏
     *   true  → 已收藏
     *
     * ⚠️ @JsonInclude(NON_NULL) 只丢 null，不丢 false ——
     *   所以"已登录未收藏"时响应里明确有 "favorited": false。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean favorited;

    /** 发布时间 */
    private LocalDateTime createTime;

    /** 最后更新时间 */
    private LocalDateTime updateTime;
}
