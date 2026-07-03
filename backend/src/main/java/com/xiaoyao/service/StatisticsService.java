package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingMapper;
import com.xiaoyao.mapper.UserMapper;
import com.xiaoyao.vo.StatisticsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理后台统计服务
 *
 * 聚合查询：总信息数、用户数、按分类统计、近 7 天每日发布数。
 *
 * 设计要点：
 *   - 一次接口调用返回全部指标 → 避免仪表板首屏发多个请求造成瀑布式加载
 *   - 每个统计项独立可测；组装逻辑集中在 getStatistics() 里
 *   - 分类统计走 GROUP BY + selectMaps，避免 N+1 查询
 *   - "近 7 天每日"用 Java 侧补齐零值（无发布记录的那天返回 count=0），
 *     不依赖 MySQL 生成序列（不同 DB 兼容性差）
 */
@Service
@RequiredArgsConstructor
public class StatisticsService
{

    private final ListingMapper listingMapper;
    private final UserMapper userMapper;
    private final CategoryMapper categoryMapper;

    /**
     * DateTimeFormatter：JDK 8+ 的线程安全日期格式化器
     * 相较于 SimpleDateFormat 不需要每个方法内 new 一次
     */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

    /**
     * 组装完整统计数据
     */
    public StatisticsVO getStatistics()
    {
        StatisticsVO vo = new StatisticsVO();
        vo.setTotalListings(countTotalListings());
        vo.setTotalUsers(countTotalUsers());
        vo.setRecentListingCount(countRecentListings(7));
        vo.setCategoryStats(getCategoryStats());
        vo.setDailyStats(getDailyStats(7));
        return vo;
    }

    /**
     * 全平台信息总数：排除已彻底删除（status=0）
     * 含正常（1）和已隐藏（2）—— 隐藏内容仍占用库存，管理员应看到
     */
    private Long countTotalListings()
    {
        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.ne("status", 0);
        Long count = listingMapper.selectCount(wrapper);
        return count != null ? count : 0L;
    }

    /**
     * 全平台用户总数：只统计 status=1 的正常用户
     * 被禁用的账号（status=0）不代表实际活跃用户
     */
    private Long countTotalUsers()
    {
        QueryWrapper<com.xiaoyao.entity.User> wrapper = new QueryWrapper<>();
        wrapper.eq("status", 1);
        Long count = userMapper.selectCount(wrapper);
        return count != null ? count : 0L;
    }

    /**
     * 近 N 天的新增信息数（含隐藏的，不含删除的）
     * 上限是 now，下限是 now - N 天
     */
    private Long countRecentListings(int days)
    {
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.ne("status", 0);
        // .ge：greater or equal，SQL 里的 >=
        wrapper.ge("create_time", since);
        Long count = listingMapper.selectCount(wrapper);
        return count != null ? count : 0L;
    }

    /**
     * 按分类统计发布数量
     *
     * SQL 大致等价于：
     *   SELECT category_id, COUNT(*) AS count
     *   FROM listing
     *   WHERE status != 0
     *   GROUP BY category_id
     *
     * 拿到 category_id → count 的 Map 后，再关联 category 表补上 name。
     * 用一次 selectList 拉全部分类，Java 侧做拼装，避免逐个 selectById 造成 N+1。
     */
    private List<StatisticsVO.CategoryStat> getCategoryStats()
    {
        // 步骤 1：GROUP BY 拿到 categoryId → count 的映射
        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        // .select：指定 SELECT 里的列（不写就是 SELECT *）
        // 这里拼上 COUNT 聚合和别名 cnt，用 selectMaps 才能取到 cnt 字段
        wrapper.select("category_id", "COUNT(*) AS cnt");
        wrapper.ne("status", 0);
        // .groupBy：SQL 里的 GROUP BY 子句
        wrapper.groupBy("category_id");
        // selectMaps：返回 List<Map<String, Object>>，键名对应 SQL 里的列名/别名
        List<Map<String, Object>> raw = listingMapper.selectMaps(wrapper);

        // 步骤 2：拉所有分类（一次查询，避免 N+1）
        List<Category> allCategories = categoryMapper.selectList(null);
        Map<Long, String> categoryNames = allCategories.stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));

        // 步骤 3：拼装
        List<StatisticsVO.CategoryStat> result = new ArrayList<>(raw.size());
        for (Map<String, Object> row : raw)
        {
            StatisticsVO.CategoryStat stat = new StatisticsVO.CategoryStat();
            // 从 Map 取值需要强转，且注意数据库返回可能是 Integer 或 Long，
            // 用 Number 兜住不出错
            Long categoryId = ((Number) row.get("category_id")).longValue();
            Long count = ((Number) row.get("cnt")).longValue();
            stat.setCategoryId(categoryId);
            stat.setCategoryName(categoryNames.getOrDefault(categoryId, "未知分类"));
            stat.setCount(count);
            result.add(stat);
        }
        return result;
    }

    /**
     * 近 N 天每日发布数
     *
     * 处理思路：
     *   1. 查最近 N 天所有非删除 listing 的 create_time
     *   2. Java 侧按日期分组计数
     *   3. 补齐"没发布的那天"为 0（图表折线不能断）
     *
     * 为什么不在 SQL 里 DATE_FORMAT + GROUP BY？
     *   - v1 数据量小（1 万条内），Java 侧分组开销可忽略
     *   - 避免 SQL 方言差异（MySQL 有 DATE()，PostgreSQL 是 DATE_TRUNC，SQLite 又不一样）
     *   - 补零值也更好实现
     */
    private List<StatisticsVO.DailyStat> getDailyStats(int days)
    {
        LocalDate today = LocalDate.now();
        LocalDate startDay = today.minusDays(days - 1L);  // 含今天共 days 天
        LocalDateTime startTime = startDay.atStartOfDay();

        // 只查 create_time，减少网络传输量
        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.select("create_time");
        wrapper.ne("status", 0);
        wrapper.ge("create_time", startTime);
        List<Listing> recent = listingMapper.selectList(wrapper);

        // 按日期分组计数
        Map<String, Long> countByDate = new HashMap<>();
        for (Listing l : recent)
        {
            if (l.getCreateTime() == null) continue;
            String dateKey = l.getCreateTime().toLocalDate().format(DATE_FORMAT);
            countByDate.merge(dateKey, 1L, Long::sum);
        }

        // 补零：从 startDay 到 today 每天都要有一条记录
        List<StatisticsVO.DailyStat> result = new ArrayList<>(days);
        for (int i = 0; i < days; i++)
        {
            LocalDate d = startDay.plusDays(i);
            String key = d.format(DATE_FORMAT);
            StatisticsVO.DailyStat stat = new StatisticsVO.DailyStat();
            stat.setDate(key);
            stat.setCount(countByDate.getOrDefault(key, 0L));
            result.add(stat);
        }
        return result;
    }
}
