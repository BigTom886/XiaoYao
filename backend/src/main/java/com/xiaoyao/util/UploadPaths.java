package com.xiaoyao.util;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;

/**
 * 上传目录解析工具
 *
 * <p><b>为什么需要这个类</b>：上传目录以前是用 {@code System.getProperty("user.dir")} 算出来的，
 * 而 user.dir 是<b>进程的当前工作目录</b>，不是代码所在目录：
 * <ul>
 *   <li>在 {@code backend/} 目录下执行 {@code mvn spring-boot:run} → user.dir = {@code backend/} ✓</li>
 *   <li>在 IDE 里点"运行"启动 → user.dir = <b>项目根目录</b>（IDE 把工作目录设成工程根）✗</li>
 * </ul>
 * 两种启动方式算出两个不同的目录，而"写文件"和"读文件"用的是同一份配置 ——
 * 于是在 IDE 下就变成：文件写到 A 目录、静态资源映射却去读 B 目录。
 * 表现是<b>接口返回的图片路径完全正常，页面上却全是破图</b>，而且极难定位。
 *
 * <p>所以这里把上传目录锚定到<b>后端模块目录</b>（含 {@code pom.xml} 的那一层），
 * 它跟进程从哪儿启动、从哪个目录启动完全无关。
 *
 * <p>目录约定（三个地方必须一致，否则又会出现"写进去读不到"）：
 * <pre>
 *   &lt;后端模块目录&gt;/uploads/          ← uploadsRoot()，被 /uploads/** 静态映射覆盖
 *   &lt;后端模块目录&gt;/uploads/listings/ ← 用户上传的图片落在这里
 *   /uploads/listings/xxx.png          ← 对外 URL
 * </pre>
 */
public final class UploadPaths
{

    /**
     * 覆盖上传根目录的系统属性名（也支持同名环境变量 {@link #UPLOAD_DIR_ENV}）
     *
     * 部署到别的机器、不想把图片放在项目目录里时用它。
     * 给了绝对路径就完全听它的，不再看模块目录在哪。
     */
    public static final String UPLOAD_DIR_PROPERTY = "xiaoyao.upload.dir";

    /** 覆盖上传根目录的环境变量名 */
    public static final String UPLOAD_DIR_ENV = "XIAOYAO_UPLOAD_DIR";

    /**
     * 标识"后端模块目录"的文件名
     * 本项目只有 {@code backend/pom.xml}，往上找到它就说明找到了模块目录
     */
    private static final String MODULE_MARKER = "pom.xml";

    /**
     * 向上查找模块目录的最大层数
     * 正常情况下 2 层之内就找到了（target/classes → target → backend），
     * 这个上限只是防止目录结构异常时无限往上找
     */
    private static final int MAX_SEARCH_DEPTH = 10;

    /** 上传根目录的默认目录名（相对于后端模块目录） */
    private static final String DEFAULT_UPLOAD_DIR_NAME = "uploads";

    /** 图片默认存放的子目录名（相对于上传根目录） */
    private static final String DEFAULT_LISTINGS_DIR_NAME = "listings";

    /**
     * 工具类不允许实例化
     */
    private UploadPaths()
    {
    }

    /**
     * 后端模块目录：包含 {@code pom.xml} 的那一层
     *
     * <p>推导顺序：
     * <ol>
     *   <li>从<b>代码所在位置</b>往上找：开发/测试时是 {@code backend/target/classes}，
     *       打包后是 {@code backend/target/app.jar}，两种都能往上摸到 {@code backend/}</li>
     *   <li>从 {@code java.class.path} 的第一项往上找（{@code java -jar} 时就是那个 jar）</li>
     *   <li>代码位置都读不到（极少数容器环境）时，退回从进程工作目录往上找</li>
     *   <li>还是找不到，就用进程工作目录 —— 至少不会崩</li>
     * </ol>
     *
     * @return 后端模块目录的绝对路径
     */
    public static Path moduleDir()
    {
        Path fromCode = searchModuleDir(codeSourceDir());
        if (fromCode != null)
        {
            return fromCode;
        }
        Path fromClasspath = searchModuleDir(classpathDir());
        if (fromClasspath != null)
        {
            return fromClasspath;
        }
        Path cwd = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromCwd = searchModuleDir(cwd);
        return fromCwd != null ? fromCwd : cwd;
    }

    /**
     * 上传根目录：{@code /uploads/**} 静态映射覆盖的那个目录
     *
     * <p>默认是 {@code <后端模块目录>/uploads/}。
     * 设了系统属性 {@code xiaoyao.upload.dir} 或环境变量 {@code XIAOYAO_UPLOAD_DIR} 时用那个（绝对路径）。
     *
     * @return 上传根目录的绝对路径
     */
    public static Path uploadsRoot()
    {
        String override = System.getProperty(UPLOAD_DIR_PROPERTY);
        if (override == null || override.isBlank())
        {
            override = System.getenv(UPLOAD_DIR_ENV);
        }
        if (override != null && !override.isBlank())
        {
            return Paths.get(override.trim()).toAbsolutePath().normalize();
        }
        return moduleDir().resolve(DEFAULT_UPLOAD_DIR_NAME);
    }

    /**
     * 解析配置里的上传路径（{@code upload.path}）
     *
     * <p>规则：
     * <ul>
     *   <li>空值 → {@code <上传根目录>/listings}</li>
     *   <li>绝对路径 → 原样使用（测试环境就用它把文件写到 target 下，不污染真实目录）</li>
     *   <li>相对路径 → 相对于<b>上传根目录</b>解析（默认 {@code listings}）</li>
     * </ul>
     *
     * @param configured 配置里的原始值
     * @return 解析后的绝对路径
     */
    public static Path resolveUploadRoot(String configured)
    {
        if (configured == null || configured.isBlank())
        {
            return uploadsRoot().resolve(DEFAULT_LISTINGS_DIR_NAME);
        }
        Path path = Paths.get(configured.trim());
        if (path.isAbsolute())
        {
            return path.normalize();
        }
        return uploadsRoot().resolve(path).normalize();
    }

    /**
     * 代码所在目录
     *
     * <p>开发/测试时是 {@code target/classes}（目录），打包后是 {@code target/xxx.jar}（文件），
     * 这里统一返回它所在的目录，方便往上找模块目录。
     *
     * <p>打包运行（{@code java -jar}）时情况更绕：Spring Boot 的
     * {@code LaunchedClassLoader} 会把类位置报成
     * {@code jar:file:/…/xxx.jar!/BOOT-INF/classes!/} —— 这不是一个文件系统路径，
     * {@code Paths.get(uri)} 会直接抛异常。所以这里先把 {@code jar:} 前缀剥掉、
     * 截到第一个 {@code !/} 为止，拿到真正的外层 jar 路径。
     */
    private static Path codeSourceDir()
    {
        try
        {
            CodeSource codeSource = UploadPaths.class.getProtectionDomain().getCodeSource();
            if (codeSource == null)
            {
                return null;
            }
            URL location = codeSource.getLocation();
            if (location == null)
            {
                return null;
            }
            String raw = location.toString();
            Path path;
            if ("jar".equals(location.getProtocol()))
            {
                // 形如 jar:file:/D:/x/backend/target/app.jar!/BOOT-INF/classes!/
                int end = raw.indexOf("!/");
                String inner = end > 4 ? raw.substring(4, end) : raw.substring(4);
                path = Paths.get(URI.create(inner));
            }
            else
            {
                path = Paths.get(location.toURI());
            }
            return Files.isDirectory(path) ? path : path.getParent();
        }
        catch (URISyntaxException | RuntimeException e)
        {
            // 代码位置读不出来不是致命错误，后面还有兜底
            return null;
        }
    }

    /**
     * 从 {@code java.class.path} 推代码所在目录
     *
     * <p>{@code java -jar} 启动时它就是那个 jar 的路径，是最稳的一个来源 ——
     * 上面 {@link #codeSourceDir()} 在某些容器/自定义类加载器下可能拿不到，
     * 但 JVM 的这个系统属性几乎总是有的。
     *
     * @return 代码所在目录；读不出返回 null
     */
    private static Path classpathDir()
    {
        String classpath = System.getProperty("java.class.path");
        if (classpath == null || classpath.isBlank())
        {
            return null;
        }
        // 多个条目用系统分隔符隔开，取第一个（应用自己的 classes 或 jar）
        String first = classpath.split(File.pathSeparator, 2)[0];
        try
        {
            Path path = Paths.get(first).toAbsolutePath().normalize();
            return Files.isDirectory(path) ? path : path.getParent();
        }
        catch (RuntimeException e)
        {
            return null;
        }
    }

    /**
     * 从给定目录逐层往上找带 {@code pom.xml} 的那一层
     *
     * @param start 起始目录
     * @return 找到的模块目录；找不到返回 null
     */
    private static Path searchModuleDir(Path start)
    {
        if (start == null)
        {
            return null;
        }
        Path dir = start.toAbsolutePath().normalize();
        for (int depth = 0; depth < MAX_SEARCH_DEPTH && dir != null; depth++)
        {
            if (Files.isRegularFile(dir.resolve(MODULE_MARKER)))
            {
                return dir;
            }
            dir = dir.getParent();
        }
        return null;
    }
}
