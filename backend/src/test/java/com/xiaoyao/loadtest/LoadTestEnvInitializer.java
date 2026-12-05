package com.xiaoyao.loadtest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 压测环境初始化器
 *
 * 干两件事：
 *   1. 建一个专属的压测库 xiaoyao_loadtest，把 db/schema.sql 灌进去
 *   2. 把应用的 datasource url 改指向这个库
 *
 * 为什么非要单独一个库：
 *   压测要造几万条数据。如果直接用开发库 xiaoyao，
 *   用户的真实数据会被撑大、还被压测流量搅乱，删也不是留也不是。
 *   单独一个库，跑完直接 DROP DATABASE 就行，不留痕。
 *
 * 为什么要用 ApplicationContextInitializer 而不是 @BeforeAll：
 *   @BeforeAll 在 Spring 容器 refresh 之后才跑，
 *   那时候 Hikari 已经拿连接去连数据库了 —— 而库还不存在，容器直接启动失败。
 *   Initializer 在容器 refresh 之前执行，正好赶在数据源创建之前把库准备好。
 *
 * 账号密码从哪来：
 *   直接从 Environment 里读 application-dev.yml 已经配好的那一份，
 *   代码里不写死任何口令，也不落盘到任何新文件。
 */
public class LoadTestEnvInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext>
{

    private static final Logger log = LoggerFactory.getLogger(LoadTestEnvInitializer.class);

    /** 压测专用库名 */
    public static final String LOADTEST_DB = "xiaoyao_loadtest";

    /**
     * jdbc:mysql://主机:端口/库名?参数
     * 捕获 host:port 和库名两段，方便把库名换掉
     */
    private static final Pattern JDBC_URL = Pattern.compile(
            "^(jdbc:mysql://)([^/?]+)/([^/?]+)(.*)$");

    @Override
    public void initialize(ConfigurableApplicationContext context)
    {
        ConfigurableEnvironment env = context.getEnvironment();

        String url = env.getProperty("spring.datasource.url");
        String username = env.getProperty("spring.datasource.username");
        String password = env.getProperty("spring.datasource.password");

        if (url == null || !url.startsWith("jdbc:mysql:"))
        {
            throw new IllegalStateException(
                    "压测需要真实的 MySQL，但当前 spring.datasource.url = " + url
                            + "。请确认 dev profile 已激活（@ActiveProfiles(\"dev\")），"
                            + "并且 application-dev.yml 指向本机 MySQL。");
        }

        String loadtestUrl = buildLoadtestUrl(url);
        log.info("压测数据库：{} → {}", url, loadtestUrl);

        // 第一步：建库 + 建表
        createDatabase(url, username, password);
        applySchema(loadtestUrl, username, password);

        // 第二步：把容器的数据源改指向压测库
        // addFirst → 优先级最高，压过 application-dev.yml 里的原配置
        Map<String, Object> overrides = new HashMap<>();
        overrides.put("spring.datasource.url", loadtestUrl);
        // 主环境把每条 SQL 打到 stdout，压测几千个请求会刷爆控制台，
        // 而且 IO 本身就会拖慢被测接口 —— 压测必须关掉
        overrides.put("mybatis-plus.configuration.log-impl",
                "org.apache.ibatis.logging.nologging.NoLoggingImpl");
        overrides.put("logging.level.com.xiaoyao", "warn");
        env.getPropertySources().addFirst(new MapPropertySource("loadtest-overrides", overrides));

        log.info("压测环境准备完成，数据源已切换到 {}", loadtestUrl);
    }

    /**
     * 把 url 里的库名换成压测库
     */
    static String buildLoadtestUrl(String url)
    {
        Matcher m = JDBC_URL.matcher(url);
        if (!m.matches())
        {
            throw new IllegalStateException("无法解析 jdbc url: " + url);
        }
        return m.group(1) + m.group(2) + "/" + LOADTEST_DB + m.group(4);
    }

    /**
     * 连到 MySQL 服务器（不指定库），建库
     */
    private void createDatabase(String url, String username, String password)
    {
        Matcher m = JDBC_URL.matcher(url);
        if (!m.matches())
        {
            throw new IllegalStateException("无法解析 jdbc url: " + url);
        }
        // 连到服务器层面： jdbc:mysql://host:port/?参数
        String serverUrl = m.group(1) + m.group(2) + "/" + m.group(4);

        try (Connection conn = openConnection(serverUrl, username, password);
             Statement st = conn.createStatement())
        {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS " + LOADTEST_DB
                    + " DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            log.info("压测库 {} 已就绪", LOADTEST_DB);
        }
        catch (SQLException e)
        {
            throw new IllegalStateException("创建压测库失败: " + e.getMessage(), e);
        }
    }

    /**
     * 把 db/schema.sql 灌进压测库
     *
     * 读的是主资源里的 schema.sql（classpath:db/schema.sql），
     * 和开发库建表用的是同一份脚本，保证表结构一致。
     */
    private void applySchema(String loadtestUrl, String username, String password)
    {
        String sql = readSchema();
        try (Connection conn = openConnection(loadtestUrl, username, password);
             Statement st = conn.createStatement())
        {
            // 先按"子表在前"的顺序清掉上一轮的表。
            // schema.sql 里的 DROP 顺序是 sys_user → category → listing，
            // 而 listing 上有指向 sys_user 的外键，直接 drop sys_user 会被 MySQL 拦下：
            //   "Cannot drop table 'sys_user' referenced by a foreign key constraint"
            // 压测库是专用库，表可以直接删干净重来。
            for (String table : new String[]{"listing", "category", "sys_user"})
            {
                st.execute("DROP TABLE IF EXISTS " + table);
            }

            for (String statement : splitStatements(sql))
            {
                st.execute(statement);
            }
            log.info("压测库表结构初始化完成");
        }
        catch (SQLException e)
        {
            throw new IllegalStateException("初始化压测库表结构失败: " + e.getMessage(), e);
        }
    }

    private String readSchema()
    {
        try (InputStream in = LoadTestEnvInitializer.class.getClassLoader()
                .getResourceAsStream("db/schema.sql"))
        {
            if (in == null)
            {
                throw new IllegalStateException("classpath 里找不到 db/schema.sql");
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
        catch (IOException e)
        {
            throw new IllegalStateException("读取 db/schema.sql 失败", e);
        }
    }

    /**
     * 按分号切分 SQL
     *
     * 先去掉整行注释，再去掉 USE 库名那句（我们要往压测库里建表，
     * 脚本里的 USE xiaoyao 会把目标库改回开发库），
     * 最后按分号切。脚本里没有字符串内含分号的情况，直接切是安全的。
     */
    static java.util.List<String> splitStatements(String sql)
    {
        java.util.List<String> result = new java.util.ArrayList<>();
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
     * MySQL 8 默认用 caching_sha2_password，客户端第一次连要向服务端要公钥，
     * 而 Connector/J 默认不允许（allowPublicKeyRetrieval=false），
     * 没开 SSL 就会报 "Public Key Retrieval is not allowed"。
     * 所以第一次失败时补上这个参数重试一次。
     */
    private Connection openConnection(String url, String username, String password) throws SQLException
    {
        try
        {
            return DriverManager.getConnection(url, username, password);
        }
        catch (SQLException e)
        {
            if (!url.contains("allowPublicKeyRetrieval") && e.getMessage() != null
                    && e.getMessage().contains("Public Key Retrieval"))
            {
                String separator = url.contains("?") ? "&" : "?";
                return DriverManager.getConnection(url + separator + "allowPublicKeyRetrieval=true",
                        username, password);
            }
            throw e;
        }
    }
}
