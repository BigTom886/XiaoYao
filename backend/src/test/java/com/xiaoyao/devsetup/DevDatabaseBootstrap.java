package com.xiaoyao.devsetup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 开发库初始化工具（一次性）
 *
 * 解决的问题：
 *   项目没有配 spring.sql.init，启动时不会自动建表。新机器上第一次跑起来只会得到
 *   "Unknown database 'xiaoyao'"，然后接口全 500 —— 但错误信息看不出是缺库，
 *   很像是代码写坏了。
 *
 * 做三件事：
 *   1. 按 application-dev.yml 里的连接信息，CREATE DATABASE IF NOT EXISTS
 *   2. 灌 db/schema.sql 建表
 *   3. 灌 db/data.sql 写入初始分类和管理员账号
 *
 * 账号密码从哪来：
 *   运行时读 application-dev.yml，代码里不写死任何口令 ——
 *   避免把口令复制进第二个文件、多一处要同步、也多一处会泄露。
 *
 * ⚠️ 会清空数据：
 *   schema.sql 里是 DROP TABLE IF EXISTS。这个工具只适合"库还不存在"的首次初始化。
 *   已经有数据的库请改用 db/migration-v2-indexes.sql 这类增量脚本。
 */
public final class DevDatabaseBootstrap
{

    private static final Logger log = LoggerFactory.getLogger(DevDatabaseBootstrap.class);

    /** jdbc:mysql://主机:端口/库名?参数 —— 捕获"主机:端口"和"库名"两段 */
    private static final Pattern JDBC_URL = Pattern.compile(
            "^(jdbc:mysql://)([^/?]+)/([^/?]+)(.*)$");

    private DevDatabaseBootstrap()
    {
    }

    /**
     * 读取 application-dev.yml 里的数据源配置并完成初始化
     */
    public static void bootstrapFromDevProfile() throws Exception
    {
        DataSourceConfig config = readDevDataSource();

        String targetDb = databaseName(config.url());
        log.info("开发库初始化：目标库 = {}", targetDb);

        createDatabase(config, targetDb);
        applyScript(config, targetDb, "db/schema.sql");
        applyScript(config, targetDb, "db/data.sql");

        log.info("开发库初始化完成：{}.{} 已就绪", jdbcHost(config.url()), targetDb);
    }

    /* ==================== 配置读取 ==================== */

    /**
     * 数据源配置（包内可见：造数据的 DevDataSeeder 也用它，避免维护第二份读取逻辑）
     */
    record DataSourceConfig(String url, String username, String password)
    {
    }

    /**
     * 读 application-dev.yml 里的数据源配置
     *
     * 为什么不用 @SpringBootTest 拿这些配置：
     *   那个会真正去连数据库，而库还不存在 —— 上下文启动就失败了，
     *   根本轮不到我们建库。这里只读文件，不碰容器。
     */
    static DataSourceConfig readDevDataSource() throws IOException
    {
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load("dev", new ClassPathResource("application-dev.yml"));
        if (sources.isEmpty())
        {
            throw new IllegalStateException("读取不到 application-dev.yml");
        }
        PropertySource<?> source = sources.get(0);

        // 注意：不能写 (String) source.getProperty(...)。
        // YAML 里 password: 123456 会被 SnakeYAML 解析成 Integer，
        // 直接强转会在运行期抛 ClassCastException。
        // 统一走 String.valueOf，数字口令也能正常转成 "123456"
        String url = asString(source.getProperty("spring.datasource.url"));
        String username = asString(source.getProperty("spring.datasource.username"));
        String password = asString(source.getProperty("spring.datasource.password"));

        if (url == null || username == null)
        {
            throw new IllegalStateException("application-dev.yml 里缺少 spring.datasource.url 或 username");
        }
        return new DataSourceConfig(url, username, password == null ? "" : password);
    }

    private static String asString(Object value)
    {
        return value == null ? null : String.valueOf(value);
    }

    private static String databaseName(String url)
    {
        Matcher m = JDBC_URL.matcher(url);
        if (!m.matches())
        {
            throw new IllegalStateException("无法解析 jdbc url: " + url);
        }
        return m.group(3);
    }

    private static String jdbcHost(String url)
    {
        Matcher m = JDBC_URL.matcher(url);
        return m.matches() ? m.group(2) : url;
    }

    /* ==================== 实际动作 ==================== */

    private static void createDatabase(DataSourceConfig config, String dbName) throws SQLException
    {
        Matcher m = JDBC_URL.matcher(config.url());
        if (!m.matches())
        {
            throw new IllegalStateException("无法解析 jdbc url: " + config.url());
        }
        // 连到"服务器"层面（不指定库），否则连不存在的库会直接报 Unknown database
        String serverUrl = m.group(1) + m.group(2) + "/" + m.group(4);

        try (Connection conn = openConnection(serverUrl, config);
             Statement st = conn.createStatement())
        {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS " + dbName
                    + " DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            log.info("库 {} 已就绪", dbName);
        }
    }

    private static void applyScript(DataSourceConfig config, String dbName, String resource)
            throws SQLException, IOException
    {
        String dbUrl = config.url();
        String sql = readResource(resource);
        int executed = 0;

        try (Connection conn = openConnection(dbUrl, config);
             Statement st = conn.createStatement())
        {
            for (String statement : splitStatements(sql))
            {
                st.execute(statement);
                executed++;
            }
        }
        log.info("已执行 {}（{} 条语句）", resource, executed);
    }

    private static String readResource(String path) throws IOException
    {
        try (InputStream in = DevDatabaseBootstrap.class.getClassLoader().getResourceAsStream(path))
        {
            if (in == null)
            {
                throw new IllegalStateException("classpath 里找不到 " + path);
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)))
            {
                String line;
                while ((line = reader.readLine()) != null)
                {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString();
        }
    }

    /**
     * 按分号切分 SQL
     *
     * 去掉整行注释和 {@code USE 库名} 那两句：
     * 脚本里写的是 {@code USE xiaoyao}，但我们可能连的是别的库名（测试库等），
     * 保留它会把目标库悄悄改掉。
     */
    static List<String> splitStatements(String sql)
    {
        List<String> result = new ArrayList<>();
        StringBuilder cleaned = new StringBuilder();
        for (String line : sql.split("\n"))
        {
            String trimmed = line.trim();
            if (trimmed.startsWith("--") || trimmed.isEmpty())
            {
                continue;
            }
            if (trimmed.toUpperCase().startsWith("USE "))
            {
                continue;
            }
            cleaned.append(line).append('\n');
        }
        for (String part : cleaned.toString().split(";"))
        {
            String statement = part.trim();
            if (!statement.isEmpty())
            {
                result.add(statement);
            }
        }
        return result;
    }

    /**
     * 建立连接
     *
     * MySQL 8 默认 caching_sha2_password，客户端第一次连要向服务端要公钥，
     * 而 Connector/J 默认不允许（allowPublicKeyRetrieval=false），没开 SSL 就会报
     * "Public Key Retrieval is not allowed"。第一次失败时补上参数重试一次。
     */
    static Connection openConnection(String url, DataSourceConfig config) throws SQLException
    {
        try
        {
            return DriverManager.getConnection(url, config.username(), config.password());
        }
        catch (SQLException e)
        {
            if (!url.contains("allowPublicKeyRetrieval") && e.getMessage() != null
                    && e.getMessage().contains("Public Key Retrieval"))
            {
                String separator = url.contains("?") ? "&" : "?";
                return DriverManager.getConnection(url + separator + "allowPublicKeyRetrieval=true",
                        config.username(), config.password());
            }
            throw e;
        }
    }

    /**
     * 供排查用：确认某张表有多少行（初始化完成后可调用）
     */
    public static long countRows(String table) throws Exception
    {
        DataSourceConfig config = readDevDataSource();
        try (Connection conn = openConnection(config.url(), config);
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table))
        {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }
}
