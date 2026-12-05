package com.xiaoyao.devsetup;

import com.xiaoyao.util.UploadPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 开发环境演示数据
 *
 * 造出"一打开首页就能看到东西"的数据集：
 *   - 补齐到 10 个分类（初始脚本只塞了 4 个，筛选栏看着太空）
 *   - 8 个演示用户（密码统一 password123，可以直接登录体验"我的发布"和编辑流程）
 *   - 30 条信息：售卖/求购混合、覆盖各个分类、部分带图片、
 *     账号类信息带服务器/等级/角色名、2 条已隐藏、1 条已删除
 *   - 12 张生成出来的占位图，让详情页的图片画廊能真正打开
 *
 * 可重复执行：每次先删掉上一轮的 demo_ 用户及其信息再重建，
 * 所以不会越跑越多，也不会碰你自己注册的账号。
 *
 * ⚠️ 只写数据，不改表结构 —— 可以安全地在已有库上跑。
 *    唯一会删的是 username 以 demo_ 开头的用户和他们的信息。
 */
public final class DevDataSeeder
{

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    /** 演示账号统一密码（BCrypt 加密后入库） */
    public static final String DEMO_PASSWORD = "password123";

    /** 演示用户命名的前缀 —— 清理和重建都以它为准 */
    private static final String USER_PREFIX = "demo_";

    /** 生成多少张占位图 */
    private static final int PLACEHOLDER_IMAGE_COUNT = 12;

    /** 占位图的对外 URL 前缀 */
    private static final String IMAGE_URL_PREFIX = "/uploads/listings/demo/";

    private DevDataSeeder()
    {
    }

    /* ==================== 数据定义 ==================== */

    /** 分类：名称 + 排序权重 */
    private record SeedCategory(String name, int sortOrder)
    {
    }

    /** 演示用户：用户名后缀 + 昵称 + 联系方式 */
    private record SeedUser(String suffix, String nickname, String contact)
    {
    }

    /**
     * 一条演示信息
     *
     * imageCount：带几张图（0 表示没图，正好覆盖"没有上传图片"的占位分支）
     * server / level / character：只有游戏账号类才填，其余传 null
     * status：0-已删除, 1-正常, 2-已隐藏
     * hoursAgo：发布时间距今多少小时（让列表按时间倒序时有真实的层次感）
     */
    private record SeedListing(String category, int type, String title, String description,
                               BigDecimal price, int imageCount,
                               String server, Integer level, String character,
                               int status, int hoursAgo)
    {
    }

    private static final SeedCategory[] CATEGORIES = {
            new SeedCategory("宠物装备", 1),
            new SeedCategory("丹药", 2),
            new SeedCategory("游戏账号", 3),
            new SeedCategory("宝石", 5),
            new SeedCategory("装备强化", 6),
            new SeedCategory("坐骑", 7),
            new SeedCategory("时装外观", 8),
            new SeedCategory("游戏币", 9),
            new SeedCategory("代练服务", 10),
            new SeedCategory("其他", 99)
    };

    private static final SeedUser[] USERS = {
            new SeedUser("player01", "魔兽老兵", "QQ: 88213366"),
            new SeedUser("player02", "剑网三老炮", "微信 wxseller_02"),
            new SeedUser("player03", "学生党小陈", "qq-556677"),
            new SeedUser("player04", "手动打金", "13800138000"),
            new SeedUser("player05", "老玩家阿强", "wx: qianqiang88"),
            new SeedUser("player06", "萌新求带", "QQ 30311234"),
            new SeedUser("player07", "商人老王", "微信 laowang_game"),
            new SeedUser("player08", "代练工作室", "qq-88776655")
    };

    private static final List<SeedListing> LISTINGS = List.of(
            // —— 售卖：宠物装备 ——
            new SeedListing("宠物装备", 1, "出全套 95 级凤凰装备，属性已洗满",
                    "四件套齐全，攻击和暴击都洗到满值，可以直接上手。"
                            + "当初花了不少材料自己做的，现在换了新号用不上，低价出。"
                            + "支持看装备截图，非诚勿扰。",
                    new BigDecimal("380.00"), 2, null, null, null, 1, 1),

            new SeedListing("宠物装备", 1, "凤羽护腕 单件出售",
                    "单件凤羽护腕，属性中上，适合过渡用。价格可以小刀。",
                    new BigDecimal("45.00"), 1, null, null, null, 1, 6),

            new SeedListing("宠物装备", 1, "收一套熊猫装备，属性不限",
                    "收熊猫套装，属性不挑，便宜就行，带价私聊。",
                    null, 0, null, null, null, 1, 13),

            // —— 售卖：丹药 ——
            new SeedListing("丹药", 1, "高级丹药打包出 200 个",
                    "仓库清出来的高级丹药，200 个一起打包，单买不划算。"
                            + "一次性交易，走平台或者直接交易都行。",
                    new BigDecimal("160.00"), 0, null, null, null, 1, 2),

            new SeedListing("丹药", 1, "九转还魂丹 50 个",
                    "打副本经常用得上，剩下的用不完，低价出。",
                    new BigDecimal("35.00"), 0, null, null, null, 1, 22),

            new SeedListing("丹药", 2, "长期收各种丹药，量大价优",
                    "长期收，长期合作价格好谈。有多少要多少。",
                    null, 0, null, null, null, 1, 30),

            // —— 售卖：游戏账号（带服务器/等级/角色名）——
            new SeedListing("游戏账号", 1, "出 85 级剑客账号，装备齐全",
                    "老号了，玩了三年。全套毕业装备，坐骑时装都有，仓库里还有一堆材料。"
                            + "因为工作原因没时间玩了，忍痛出售。可以验号，支持改绑手机。",
                    new BigDecimal("1800.00"), 3, "英雄一区", 85, "剑影流光", 1, 3),

            new SeedListing("游戏账号", 1, "100 级满级法师号，纯手工",
                    "纯手工号，无任何处罚记录。满级满技能，副职业也练满了。"
                            + "账号资料完整，可以配合解绑。",
                    new BigDecimal("3200.00"), 2, "星耀三区", 100, "冰霜女王", 1, 9),

            new SeedListing("游戏账号", 1, "低等级小号，适合farm",
                    "45 级小号，装备一般，适合用来刷材料。价格便宜。",
                    new BigDecimal("120.00"), 1, "跨服战场", 45, "材料搬运工", 1, 26),

            new SeedListing("游戏账号", 2, "收一个 70 级以上的战士号",
                    "要求：无处罚记录，装备至少紫色以上。预算 800 以内。",
                    new BigDecimal("800.00"), 0, "英雄一区", null, null, 1, 5),

            // —— 售卖：宝石 ——
            new SeedListing("宝石", 1, "6 级攻击宝石 3 颗",
                    "合出来的多余宝石，属性都是攻击，打包出。",
                    new BigDecimal("270.00"), 1, null, null, null, 1, 7),

            new SeedListing("宝石", 1, "四级生命宝石，一堆便宜出",
                    "大概有二十多颗，懒得数了，都给你。适合新手过渡。",
                    new BigDecimal("60.00"), 0, null, null, null, 1, 18),

            // —— 售卖：装备强化 ——
            new SeedListing("装备强化", 1, "强化 +12 武器，成功率 100%",
                    "手工强化，不是脚本。+12 武器，附带截图，可以先看再决定。",
                    new BigDecimal("520.00"), 1, null, null, null, 1, 11),

            new SeedListing("装备强化", 2, "求人代强化 +10 防具一套",
                    "自己有材料，只需要代工费。要求老手，别给我爆了。",
                    new BigDecimal("150.00"), 0, null, null, null, 1, 40),

            // —— 售卖：坐骑 ——
            new SeedListing("坐骑", 1, "限定坐骑 青云兽，绝版",
                    "活动限定坐骑，现在已经绝版了，仓库里还有一只没用。"
                            + "喜欢收藏的可以考虑。",
                    new BigDecimal("980.00"), 2, null, null, null, 1, 15),

            new SeedListing("坐骑", 1, "普通坐骑 白鹿，便宜出",
                    "商城买多了一只，原价出。",
                    new BigDecimal("80.00"), 1, null, null, null, 1, 34),

            // —— 售卖：时装外观 ——
            new SeedListing("时装外观", 1, "限定时装 星河 全套",
                    "去年的春节限定，全套四件，带特效。穿上很显眼。",
                    new BigDecimal("450.00"), 2, null, null, null, 1, 20),

            new SeedListing("时装外观", 1, "粉色武器外观，女生适用",
                    "买重复了，原价转。",
                    new BigDecimal("68.00"), 1, null, null, null, 1, 28),

            // —— 售卖：游戏币 ——
            new SeedListing("游戏币", 1, "出 5000 万游戏币，当天到账",
                    "手动打金，账号安全。支持小额试单。",
                    new BigDecimal("320.00"), 0, null, null, null, 1, 4),

            new SeedListing("游戏币", 2, "收游戏币 1 亿，长期合作",
                    "长期收，每天都要。价格按市场价走，量大的优先。",
                    null, 0, null, null, null, 1, 8),

            // —— 售卖：代练服务 ——
            new SeedListing("代练服务", 1, "代练 60-80 级，7 天完成",
                    "工作室接单，纯手动。可以随时看进度。需要提供账号密码。",
                    new BigDecimal("400.00"), 0, null, null, null, 1, 12),

            new SeedListing("代练服务", 1, "日常任务代做，包月",
                    "包月代做日常，每天按时完成。价格可谈。",
                    new BigDecimal("120.00"), 0, null, null, null, 1, 45),

            // —— 售卖：其他 ——
            new SeedListing("其他", 1, "出售仓库材料一堆，打包价",
                    "材料种类很多，截图另发。打包更划算。",
                    new BigDecimal("200.00"), 1, null, null, null, 1, 50),

            new SeedListing("其他", 2, "求购新手礼包兑换码",
                    "有多余兑换码的朋友联系我，价格好说。",
                    null, 0, null, null, null, 1, 60),

            // —— 更多售卖，填满第二页 ——
            new SeedListing("宠物装备", 1, "90 级熊猫护甲，防御拉满",
                    "防御属性洗到顶了，PVP 很顶。",
                    new BigDecimal("260.00"), 1, null, null, null, 1, 72),

            new SeedListing("宝石", 1, "五级暴击宝石 两颗",
                    "暴击宝石，适合刺客流。",
                    new BigDecimal("140.00"), 0, null, null, null, 1, 80),

            new SeedListing("坐骑", 1, "稀有坐骑 火麒麟",
                    "活动抽的，概率很低。价格略高，诚心要再聊。",
                    new BigDecimal("1500.00"), 2, null, null, null, 1, 90),

            new SeedListing("游戏币", 1, "2000 万游戏币 秒出",
                    "急出，价格好谈。",
                    new BigDecimal("130.00"), 0, null, null, null, 1, 100),

            // —— 已隐藏 / 已删除：用来验证后台和管理逻辑 ——
            new SeedListing("其他", 1, "这条被管理员隐藏了",
                    "在公开列表里看不到，但在发布者的「我的发布」里能看到「已隐藏」标记。",
                    new BigDecimal("10.00"), 0, null, null, null, 2, 66),

            new SeedListing("丹药", 1, "这条已经被删除",
                    "status=0，只有管理后台按「已删除」筛选时才看得到。",
                    new BigDecimal("10.00"), 0, null, null, null, 0, 70),

            new SeedListing("时装外观", 1, "被隐藏的时装，测试用",
                    "同样用于验证隐藏状态的展示。",
                    new BigDecimal("20.00"), 1, null, null, null, 2, 95)
    );

    /* ==================== 执行 ==================== */

    /**
     * 写入演示数据，返回写入了多少条信息
     */
    public static int seed() throws Exception
    {
        DevDatabaseBootstrap.DataSourceConfig config = DevDatabaseBootstrap.readDevDataSource();

        try (Connection conn = DevDatabaseBootstrap.openConnection(config.url(), config))
        {
            conn.setAutoCommit(false);
            try
            {
                int removed = clearPreviousDemoData(conn);
                log.info("清理上一轮演示数据：{} 条信息 + 对应账号", removed);

                Map<String, Long> categoryIds = ensureCategories(conn);
                List<Long> userIds = createUsers(conn);
                generatePlaceholderImages();

                int inserted = insertListings(conn, categoryIds, userIds);
                conn.commit();

                log.info("演示数据写入完成：{} 个分类, {} 个演示账号, {} 条信息",
                        categoryIds.size(), userIds.size(), inserted);
                return inserted;
            }
            catch (Exception e)
            {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * 删掉上一轮的演示数据
     *
     * 先删 listing 再删 user：虽然建表时有 ON DELETE CASCADE，
     * 但显式删一遍更直观，也不依赖外键行为。
     */
    private static int clearPreviousDemoData(Connection conn) throws SQLException
    {
        int removed;
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM listing WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)"))
        {
            ps.setString(1, USER_PREFIX + "%");
            removed = ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM sys_user WHERE username LIKE ?"))
        {
            ps.setString(1, USER_PREFIX + "%");
            ps.executeUpdate();
        }
        // 清掉旧的占位图，避免换了图之后残留一堆孤儿文件
        Path imageDir = Paths.get(uploadRoot(), "demo");
        if (Files.isDirectory(imageDir))
        {
            try (var stream = Files.list(imageDir))
            {
                for (Path p : stream.toList())
                {
                    Files.deleteIfExists(p);
                }
            }
            catch (IOException e)
            {
                log.warn("清理旧占位图失败（不影响数据写入）: {}", e.getMessage());
            }
        }
        return removed;
    }

    /**
     * 补齐分类，返回 分类名 → id 的映射
     *
     * 已存在的分类（初始脚本塞的 4 个）直接复用，不重复插入
     */
    private static Map<String, Long> ensureCategories(Connection conn) throws SQLException
    {
        Map<String, Long> ids = new HashMap<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name FROM category"))
        {
            while (rs.next())
            {
                ids.put(rs.getString("name"), rs.getLong("id"));
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO category (name, icon, sort_order, status, create_time, update_time) "
                        + "VALUES (?, NULL, ?, 1, NOW(), NOW())",
                Statement.RETURN_GENERATED_KEYS))
        {
            for (SeedCategory c : CATEGORIES)
            {
                if (ids.containsKey(c.name()))
                {
                    continue;
                }
                ps.setString(1, c.name());
                ps.setInt(2, c.sortOrder());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys())
                {
                    if (keys.next())
                    {
                        ids.put(c.name(), keys.getLong(1));
                    }
                }
            }
        }
        return ids;
    }

    /**
     * 创建演示用户，返回 id 列表（按 USERS 的顺序）
     */
    private static List<Long> createUsers(Connection conn) throws SQLException
    {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        // 所有演示账号用同一个密码，加密一次就够了 —— BCrypt 很慢，
        // 循环里调 8 次会白等一秒多
        String hash = encoder.encode(DEMO_PASSWORD);

        List<Long> ids = new ArrayList<>(USERS.length);
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO sys_user (username, password, nickname, contact, role, status, create_time, update_time) "
                        + "VALUES (?, ?, ?, ?, 0, 1, ?, NOW())",
                Statement.RETURN_GENERATED_KEYS))
        {
            // 让注册时间也分散开，详情页的"注册于"才不是一个时间点
            LocalDateTime now = LocalDateTime.now();
            for (int i = 0; i < USERS.length; i++)
            {
                SeedUser u = USERS[i];
                ps.setString(1, USER_PREFIX + u.suffix());
                ps.setString(2, hash);
                ps.setString(3, u.nickname());
                ps.setString(4, u.contact());
                ps.setTimestamp(5, Timestamp.valueOf(now.minusDays(30L * (USERS.length - i))));
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys())
                {
                    if (keys.next())
                    {
                        ids.add(keys.getLong(1));
                    }
                }
            }
        }
        return ids;
    }

    /**
     * 插入演示信息
     */
    private static int insertListings(Connection conn, Map<String, Long> categoryIds, List<Long> userIds)
            throws SQLException
    {
        String sql = "INSERT INTO listing (type, category_id, title, description, price, images, contact, "
                + "user_id, server_name, account_level, character_name, status, create_time, update_time) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        LocalDateTime now = LocalDateTime.now();
        int inserted = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql))
        {
            for (int i = 0; i < LISTINGS.size(); i++)
            {
                SeedListing l = LISTINGS.get(i);

                Long categoryId = categoryIds.get(l.category());
                if (categoryId == null)
                {
                    // 分类表被改过名字之类的意外情况：跳过而不是让整批失败
                    log.warn("分类「{}」不存在，跳过信息「{}」", l.category(), l.title());
                    continue;
                }

                Long userId = userIds.get(i % userIds.size());
                SeedUser owner = USERS[i % USERS.length];

                ps.setInt(1, l.type());
                ps.setLong(2, categoryId);
                ps.setString(3, l.title());
                ps.setString(4, l.description());

                if (l.price() == null)
                {
                    ps.setNull(5, Types.DECIMAL);
                }
                else
                {
                    ps.setBigDecimal(5, l.price());
                }

                ps.setString(6, imageUrls(i, l.imageCount()));
                ps.setString(7, owner.contact());
                ps.setLong(8, userId);
                ps.setString(9, l.server());

                if (l.level() == null)
                {
                    ps.setNull(10, Types.INTEGER);
                }
                else
                {
                    ps.setInt(10, l.level());
                }

                ps.setString(11, l.character());
                ps.setInt(12, l.status());

                Timestamp createdAt = Timestamp.valueOf(now.minusHours(l.hoursAgo()));
                ps.setTimestamp(13, createdAt);
                ps.setTimestamp(14, createdAt);

                ps.executeUpdate();
                inserted++;
            }
        }
        return inserted;
    }

    /**
     * 给第 index 条信息分配 imageCount 张图
     *
     * 轮换着用那 12 张占位图，既有重复也不会全是同一张。
     * 返回 null 表示没有图片 —— 让 JSON 里是 null 而不是空串，和真实数据一致。
     */
    private static String imageUrls(int index, int imageCount)
    {
        if (imageCount <= 0)
        {
            return null;
        }
        List<String> urls = new ArrayList<>(imageCount);
        for (int k = 0; k < imageCount; k++)
        {
            int n = (index * 3 + k) % PLACEHOLDER_IMAGE_COUNT + 1;
            urls.add(IMAGE_URL_PREFIX + n + ".png");
        }
        return String.join(",", urls);
    }

    /* ==================== 占位图 ==================== */

    /**
     * 生成若干张竖版占位图
     *
     * 尺寸按手机截图来（720 × 1280，约 9:16）：
     *   之前生成的是 600×400 的横版图，而本项目是手游交易站，
     *   真实数据几乎全是竖屏截图。占位图如果还是横版，
     *   就看不出"封面用 3:4、主图用 contain"这套适配到底有没有效果。
     *
     * 为什么会用真的写文件而不是在库里填假 URL：
     *   详情页和列表封面都会去请求这些地址，文件不存在就全是破图 ——
     *   那还不如不放图。用 JDK 自带的 ImageIO 生成，不引入任何依赖。
     */
    private static void generatePlaceholderImages() throws IOException
    {
        Path dir = Paths.get(uploadRoot(), "demo");
        Files.createDirectories(dir);

        Color[] colors = {
                new Color(0x1677ff), new Color(0x52c41a), new Color(0xfaad14),
                new Color(0xff4d4f), new Color(0x722ed1), new Color(0x13c2c2),
                new Color(0xeb2f96), new Color(0xfa8c16), new Color(0x2f54eb),
                new Color(0xa0d911), new Color(0x8c8c8c), new Color(0x096dd9)
        };

        int width = 720;
        int height = 1280;

        for (int i = 0; i < PLACEHOLDER_IMAGE_COUNT; i++)
        {
            BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            try
            {
                // 底色
                g.setColor(colors[i % colors.length]);
                g.fillRect(0, 0, width, height);

                // 右上角一团高光，避免整张图是死板的纯色
                g.setColor(new Color(255, 255, 255, 40));
                g.fillOval(width - 320, -160, 480, 480);

                // 顶部模拟状态栏，让占位图看起来像"手机截图"
                g.setColor(new Color(0, 0, 0, 40));
                g.fillRect(0, 0, width, 56);
                g.setColor(new Color(255, 255, 255, 200));
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 24));
                g.drawString("12:00", 24, 38);
                g.drawString("5G  ▮▮▮", width - 150, 38);

                // 中间大号编号
                g.setColor(Color.WHITE);
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 220));
                String text = String.valueOf(i + 1);
                int textWidth = g.getFontMetrics().stringWidth(text);
                g.drawString(text, (width - textWidth) / 2, height / 2 + 60);

                // 编号下方的说明
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 32));
                String caption = "演示截图";
                int capWidth = g.getFontMetrics().stringWidth(caption);
                g.drawString(caption, (width - capWidth) / 2, height / 2 + 180);

                // 底部模拟游戏操作栏
                g.setColor(new Color(0, 0, 0, 50));
                g.fillRect(0, height - 140, width, 140);
                g.setColor(new Color(255, 255, 255, 160));
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
                String hint = "示例图片，仅用于开发演示";
                int hintWidth = g.getFontMetrics().stringWidth(hint);
                g.drawString(hint, (width - hintWidth) / 2, height - 64);
            }
            finally
            {
                g.dispose();
            }

            ImageIO.write(img, "png", dir.resolve((i + 1) + ".png").toFile());
        }

        log.info("已生成 {} 张竖版演示图片（{}×{}）到 {}", PLACEHOLDER_IMAGE_COUNT, width, height,
                dir.toAbsolutePath());
    }

    /**
     * 上传根目录
     *
     * 用 {@link UploadPaths} 而不是 {@code user.dir}：
     * 前者锚定在后端模块目录（backend/），后者是进程工作目录 ——
     * 从 IDE 跑测试时后者是项目根目录，图片会落到和静态映射对不上的地方。
     * 解析结果与 application-dev.yml 的 upload.path（listings）保持一致，
     * 图片落在 backend/uploads/listings/demo/，正好被 /uploads/** 覆盖到。
     */
    private static String uploadRoot()
    {
        return UploadPaths.uploadsRoot().resolve("listings").toString();
    }
}
