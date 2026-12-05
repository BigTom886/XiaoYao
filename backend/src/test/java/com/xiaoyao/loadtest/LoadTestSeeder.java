package com.xiaoyao.loadtest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 压测数据播种器
 *
 * 用途：给压测准备一份"像真的一样"的数据集。
 *   - 真实库里也就几十上百条信息，压测分页查询测不出索引有没有生效
 *   - 几万条数据才能看出 ORDER BY create_time 是否走索引、
 *     批量补齐分类名/昵称的开销有多大
 *
 * 幂等：调用前先看表里有多少条，不足目标数量才补，且不会重复插入已有的分类名。
 *
 * 为什么用裸 JDBC 而不是 MyBatis-Plus 的 Mapper？
 *   播种要插几万行，Mapper 一条一条 insert 太慢；
 *   addBatch 一次打包几千条，快一个数量级。
 *
 * ⚠️ 这个类会写真实数据库（dev profile），只应由打了 @Tag("loadtest") 的测试类调用。
 */
final class LoadTestSeeder
{

    private static final Logger log = LoggerFactory.getLogger(LoadTestSeeder.class);

    /** 分类名：和 db/data.sql 里的初始分类保持一致 */
    private static final String[] CATEGORY_NAMES = {
            "宠物装备", "丹药", "游戏账号", "宝石", "装备强化", "坐骑",
            "时装外观", "游戏币", "代练服务", "其他"
    };

    /** 常用词，用来拼标题和描述，让数据看起来不那么单调 */
    private static final String[] TITLE_WORDS = {
            "出售", "收购", "转让", "低价出", "急出", "长期收", "打包出", "单出"
    };

    private static final String[] ITEM_WORDS = {
            "极品凤凰", "满级坐骑", "全套强化装备", "高级丹药", "稀有宝石",
            "毕业武器", "限定时装", "至尊账号", "高级材料", "神秘礼包"
    };

    private static final String[] SERVERS = {"一区", "二区", "三区", "跨服", "新区"};

    private LoadTestSeeder()
    {
    }

    /**
     * 确保数据库里至少有 targetListings 条信息
     *
     * @param dataSource      数据源
     * @param targetListings  目标信息条数
     * @param targetUsers     目标用户条数
     * @return 实际播种的信息条数（0 表示本来就够，不需要补）
     */
    static long ensureData(DataSource dataSource, int targetListings, int targetUsers) throws SQLException
    {
        long existingListings = countRows(dataSource, "listing");
        long existingUsers = countRows(dataSource, "sys_user");
        long existingCategories = countRows(dataSource, "category");

        log.info("压测数据现状：listing={} 条, sys_user={} 条, category={} 条",
                existingListings, existingUsers, existingCategories);

        if (existingListings >= targetListings && existingUsers >= targetUsers)
        {
            log.info("数据量已达标，跳过播种");
            return 0;
        }

        try (Connection conn = dataSource.getConnection())
        {
            long categoryCount = ensureCategories(conn);
            long userCount = ensureUsers(conn, targetUsers);
            long seeded = seedListings(conn, existingListings, targetListings, categoryCount, userCount);

            log.info("压测数据播种完成：新增 listing {} 条，可用 category {} 个, sys_user {} 个",
                    seeded, categoryCount, userCount);
            return seeded;
        }
    }

    private static long countRows(DataSource dataSource, String table) throws SQLException
    {
        try (Connection conn = dataSource.getConnection())
        {
            return countRows(conn, table);
        }
    }

    private static long countRows(Connection conn, String table) throws SQLException
    {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table))
        {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    /**
     * 补齐分类
     *
     * @return 全部可用的分类 id 数量
     */
    private static long ensureCategories(Connection conn) throws SQLException
    {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO category (name, icon, sort_order, status, create_time, update_time) VALUES (?, ?, ?, 1, NOW(), NOW())"))
        {
            int inserted = 0;
            int sort = 100;
            for (String name : CATEGORY_NAMES)
            {
                if (categoryExists(conn, name))
                {
                    continue;
                }
                ps.setString(1, name);
                ps.setString(2, "icon-" + name);
                ps.setInt(3, sort++);
                ps.addBatch();
                inserted++;
            }
            if (inserted > 0)
            {
                ps.executeBatch();
            }
        }
        return countRows(conn, "category");
    }

    private static boolean categoryExists(Connection conn, String name) throws SQLException
    {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM category WHERE name = ?"))
        {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next();
            }
        }
    }

    /**
     * 补齐用户
     *
     * @return 全部可用的用户 id 数量
     */
    private static long ensureUsers(Connection conn, int target) throws SQLException
    {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO sys_user (username, password, nickname, contact, role, status, create_time, update_time) "
                        + "VALUES (?, ?, ?, ?, 0, 1, NOW(), NOW())"))
        {
            int inserted = 0;
            for (int i = 0; i < target; i++)
            {
                String username = "loadtest_user_" + i;
                if (userExists(conn, username))
                {
                    continue;
                }
                ps.setString(1, username);
                // 压测账号不登录，密码随便填个合法 BCrypt 串
                ps.setString(2, "$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EO");
                ps.setString(3, "压测用户" + i);
                ps.setString(4, "contact-loadtest-" + i);
                ps.addBatch();
                inserted++;
                if (inserted % 1000 == 0)
                {
                    ps.executeBatch();
                }
            }
            ps.executeBatch();
        }
        return countRows(conn, "sys_user");
    }

    private static boolean userExists(Connection conn, String username) throws SQLException
    {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM sys_user WHERE username = ?"))
        {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next();
            }
        }
    }

    /**
     * 补齐信息
     *
     * 数据的分布刻意做得"不均匀"，模拟真实情况：
     *   - create_time 散布在最近 30 天里（这样 ORDER BY create_time DESC 才有意义）
     *   - type 一半售卖一半求购
     *   - 价格有高有低，也有 NULL（面议）
     *   - 描述长短不一（有长文本，能测出响应体大小对延迟的影响）
     */
    private static long seedListings(Connection conn, long existing, int target,
                                     long categoryCount, long userCount) throws SQLException
    {
        Random random = new Random(20260927L);
        int need = (int) Math.max(0, target - existing);
        if (need == 0)
        {
            return 0;
        }

        // 先把分类和用户的 id 取出来，播种时随机挑
        List<Long> categoryIds = queryIds(conn, "SELECT id FROM category");
        List<Long> userIds = queryIds(conn, "SELECT id FROM sys_user");
        if (categoryIds.isEmpty() || userIds.isEmpty())
        {
            throw new IllegalStateException("没有可用的分类或用户，无法播种信息");
        }

        long inserted = 0;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO listing (type, category_id, title, description, price, images, contact, user_id, "
                        + "server_name, account_level, character_name, status, create_time, update_time) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)"))
        {
            LocalDateTime now = LocalDateTime.now();
            for (int i = 0; i < need; i++)
            {
                int type = random.nextBoolean() ? 1 : 2;
                long categoryId = categoryIds.get(random.nextInt(categoryIds.size()));
                long userId = userIds.get(random.nextInt(userIds.size()));

                String title = TITLE_WORDS[random.nextInt(TITLE_WORDS.length)]
                        + ITEM_WORDS[random.nextInt(ITEM_WORDS.length)]
                        + " " + (i + 1);
                String description = buildDescription(random);

                // 10% 的信息面议（price 为 NULL）
                BigDecimal price = random.nextInt(10) == 0
                        ? null
                        : BigDecimal.valueOf(random.nextInt(1000000) / 100.0 + 0.01);

                // 三成的信息带 1~3 张图
                String images = null;
                if (random.nextInt(10) < 3)
                {
                    int imgCount = 1 + random.nextInt(3);
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k < imgCount; k++)
                    {
                        if (k > 0)
                        {
                            sb.append(',');
                        }
                        sb.append("/uploads/listings/20260927/seed")
                                .append(random.nextInt(1_000_000)).append(".jpg");
                    }
                    images = sb.toString();
                }

                boolean isAccount = categoryId % 3 == 0;
                String serverName = isAccount ? SERVERS[random.nextInt(SERVERS.length)] : null;
                Integer accountLevel = isAccount ? 1 + random.nextInt(100) : null;
                String characterName = isAccount ? "角色" + random.nextInt(10000) : null;

                // 发布时间散布在最近 30 天，越新的越多（贴近真实的新信息流）
                int minutesAgo = (int) (Math.pow(random.nextDouble(), 2) * 30 * 24 * 60);
                Timestamp createdAt = Timestamp.valueOf(now.minusMinutes(minutesAgo));

                ps.setInt(1, type);
                ps.setLong(2, categoryId);
                ps.setString(3, title);
                ps.setString(4, description);
                if (price == null)
                {
                    ps.setNull(5, java.sql.Types.DECIMAL);
                }
                else
                {
                    ps.setBigDecimal(5, price);
                }
                ps.setString(6, images);
                ps.setString(7, "qq-" + (10000 + random.nextInt(89999)));
                ps.setLong(8, userId);
                ps.setString(9, serverName);
                if (accountLevel == null)
                {
                    ps.setNull(10, java.sql.Types.INTEGER);
                }
                else
                {
                    ps.setInt(10, accountLevel);
                }
                ps.setString(11, characterName);
                ps.setTimestamp(12, createdAt);
                ps.setTimestamp(13, createdAt);
                ps.addBatch();

                if (i % 1000 == 0 && i > 0)
                {
                    inserted += countInserted(ps.executeBatch());
                }
            }
            inserted += countInserted(ps.executeBatch());
        }
        return inserted;
    }

    /**
     * 统计一次批量插入实际写进去的行数
     *
     * JDBC 的 executeBatch 返回值是每条语句的影响行数，
     * 成功插入是 1，失败是 0（Statement.SUCCESS_NO_INFO 是 -2，表示行数未知，
     * 这时按"至少写进去了"来算）。
     */
    private static long countInserted(int[] batchResults)
    {
        long count = 0;
        for (int n : batchResults)
        {
            if (n > 0)
            {
                count += n;
            }
        }
        return count;
    }

    private static List<Long> queryIds(Connection conn, String sql) throws SQLException
    {
        List<Long> ids = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql))
        {
            while (rs.next())
            {
                ids.add(rs.getLong(1));
            }
        }
        return ids;
    }

    /**
     * 拼一段长度不一的描述
     */
    private static String buildDescription(Random random)
    {
        StringBuilder sb = new StringBuilder();
        int sentences = 1 + random.nextInt(6);
        for (int i = 0; i < sentences; i++)
        {
            sb.append(ITEM_WORDS[random.nextInt(ITEM_WORDS.length)])
                    .append("，")
                    .append(SERVERS[random.nextInt(SERVERS.length)])
                    .append("，可小刀，量大从优，详情私聊。");
        }
        return sb.toString();
    }
}
