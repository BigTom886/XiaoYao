package com.xiaoyao.vo;

import lombok.Data;

import java.util.List;

/**
 * 管理后台仪表板的统计数据
 *
 * 由 StatisticsService 聚合装配后一次性返回，前端渲染统计卡片和图表用。
 * 一次接口调用拿全部数据，避免仪表板首屏拆成多个请求造成瀑布式加载。
 */
@Data
public class StatisticsVO
{

    /**
     * 全平台信息总数（不含已彻底删除的 status=0）
     * 包含正常（1）和已隐藏（2），管理员视角关心的是"库里还有多少"
     */
    private Long totalListings;

    /**
     * 全平台用户总数（status=1 正常用户，不含被禁用的）
     */
    private Long totalUsers;

    /**
     * 近 7 天新发布信息总数（含被隐藏的，但不含被删除的）
     * 用来监控"上新活跃度"
     */
    private Long recentListingCount;

    /**
     * 按分类统计的发布数量，用于饼图/柱状图
     */
    private List<CategoryStat> categoryStats;

    /**
     * 近 7 天每日发布数，用于折线图
     * 顺序：日期升序（7 天前 → 昨天/今天）
     */
    private List<DailyStat> dailyStats;

    /**
     * 分类维度统计项
     * 使用内嵌类而不是外部单独类：紧密耦合于 StatisticsVO，不会被别处复用
     */
    @Data
    public static class CategoryStat
    {
        private Long categoryId;
        private String categoryName;
        private Long count;
    }

    /**
     * 每日维度统计项
     */
    @Data
    public static class DailyStat
    {
        // ISO 日期字符串（yyyy-MM-dd），直接给前端图表用
        private String date;
        private Long count;
    }
}
