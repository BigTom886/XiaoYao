package com.xiaoyao.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 信息列表视图对象
 *
 * 公开列表、我的发布、管理后台列表三处共用同一套字段，
 * 目的是让前端只需要一个 ListingSummary 类型，不用到处做字段映射。
 *
 * 与 Entity（listing 表）的差异：
 *   1. images 由逗号分隔的存储字符串解析成数组，前端可直接遍历
 *   2. 多出 categoryName / userNickname：这两个字段在 listing 表里查不到，
 *      需要关联 category / sys_user 表，Service 层用 selectBatchIds 批量补齐
 *      （恒定 2 条查询，与页大小无关，不会退化成 N+1）
 *   3. 公开列表不返回 contact —— 联系方式属于隐私，详情页才展示。
 *      见下方 @JsonInclude 的说明。
 *
 * 字段命名与 contracts/api.md 中 GET /api/listings 的响应保持一致。
 */
@Data
public class ListingSummaryVO
{

    /** 信息 ID */
    private Long id;

    /** 发布者 ID */
    private Long userId;

    /** 类型：1-售卖, 2-求购 */
    private Integer type;

    /** 分类 ID */
    private Long categoryId;

    /** 分类名称（关联 category 表得到） */
    private String categoryName;

    /** 标题 */
    private String title;

    /** 详细描述 */
    private String description;

    /** 价格 / 预算；null 表示面议 */
    private BigDecimal price;

    /** 图片 URL 列表；由存储用的逗号分隔字符串解析而来，空列表表示没有图片 */
    private List<String> images;

    /**
     * 联系方式
     *
     * NON_NULL：公开列表不返回这个字段（值为 null 时整个键消失），
     * 只有"我的发布"和管理后台列表才带上它。
     *
     * 为什么要这样：详情页把联系方式包在"点击查看联系方式"按钮后面，
     * 目的就是避免被爬虫批量抓取。如果公开列表接口照样把 contact 明文吐出去，
     * 那道按钮就只是装饰了。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String contact;

    /** 服务器名（仅"游戏账号"类信息有） */
    private String serverName;

    /** 账号等级（仅"游戏账号"类信息有） */
    private Integer accountLevel;

    /** 角色名（仅"游戏账号"类信息有） */
    private String characterName;

    /**
     * 状态：0-已删除, 1-正常, 2-已隐藏, 3-已售出
     *
     * 公开列表恒为 1；"我的收藏"可能拿到 3，管理后台四种值都可能出现。
     */
    private Integer status;

    /** 售出时间；null 表示仍在售。前端据此展示"售出于 X" */
    private LocalDateTime soldTime;

    /** 发布者昵称（关联 sys_user 表得到；昵称为空时回退为用户名） */
    private String userNickname;

    /**
     * 浏览量：每次打开详情页 +1
     *
     * 不会是 null —— 老数据或还没被访问过的信息统一按 0 返回。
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
     * 为什么要区分"未登录"和"已登录未收藏"：
     *   前端心形按钮在这两种情况下的行为完全不同 —— 未登录点了要跳登录页，
     *   已登录未收藏点了要直接调收藏接口。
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
