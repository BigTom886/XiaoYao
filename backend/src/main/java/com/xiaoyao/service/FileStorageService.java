package com.xiaoyao.service;

import com.xiaoyao.util.UploadPaths;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 文件存储服务
 *
 * 负责把用户上传的图片保存到本地磁盘，并返回一个可通过 HTTP 访问的相对 URL。
 *
 * 存储路径结构：
 *   {upload.path}/{yyyy-MM-dd}/{uuid}.{ext}
 * 例如：
 *   D:/Github/XiaoYao/backend/uploads/listings/2026-07-02/9f3a1b2c.jpg
 *
 * 对外访问 URL（由 WebMvcConfig 里的 addResourceHandler 提供）：
 *   /uploads/listings/2026-07-02/9f3a1b2c.jpg
 *
 * ⚠️ 上传根目录由 {@link UploadPaths} 解析，**不能**用 System.getProperty("user.dir")：
 *    进程工作目录会随启动方式变化（IDE 启动时是项目根目录），
 *    一旦和 WebMvcConfig 的静态映射算出的目录对不上，就会出现"接口正常但全是破图"。
 *
 * 安全约束：
 *   - 类型白名单：只允许 JPEG / PNG / WEBP，防止用户上传可执行文件或 HTML
 *   - 大小上限 5MB：与 application.yml 的 max-file-size 保持一致
 *   - 文件名一律用 UUID 重命名：避免原文件名里的路径穿越（../../etc/passwd）和特殊字符
 */
// @Service：Spring 注解，标识这是一个业务服务类
@Service
// @Slf4j：Lombok 注解，为类自动生成一个名为 log 的 SLF4J Logger 字段
@Slf4j
public class FileStorageService
{

    /**
     * 允许的 MIME 类型白名单
     * 用 Set.of() 生成不可变集合，避免运行时被误改
     */
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    /**
     * 允许的文件扩展名白名单（用于从 contentType 反推扩展名）
     */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    /**
     * 单个文件大小上限：5MB
     * Spring 层面 application.yml 里配的 max-file-size 会先拦一次；
     * 这里再校验一次是防御性写法（如果将来有非 HTTP 入口调本方法，也能挡住超大文件）
     */
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024L;

    /**
     * 上传根目录的原始配置值（来自 application-dev.yml 的 upload.path）
     * 相对路径由 {@link UploadPaths#resolveUploadRoot(String)} 解析成绝对路径
     */
    // @Value：Spring 注解，把配置文件里的属性值注入到字段
    @Value("${upload.path}")
    private String configuredUploadRoot;

    /**
     * 解析后的上传根目录（绝对路径），在 init() 里赋值
     */
    private Path uploadRoot;

    /**
     * 初始化：解析上传根目录并确保它存在
     * @PostConstruct：Jakarta 注解，Bean 依赖注入完成后自动调用一次
     */
    @PostConstruct
    public void init()
    {
        try
        {
            uploadRoot = UploadPaths.resolveUploadRoot(configuredUploadRoot);
            Files.createDirectories(uploadRoot);
            log.info("上传目录已就绪: {}", uploadRoot);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("无法创建上传目录: " + configuredUploadRoot, e);
        }
    }

    /**
     * 保存单个上传文件
     *
     * @param file MultipartFile：Spring 封装的上传文件对象，含原始文件名、大小、字节流等
     * @return 可用于前端展示的相对 URL（如 /uploads/listings/2026-07-02/xxx.jpg）
     * @throws IllegalArgumentException 类型不合法 / 尺寸超限 时抛出，被 GlobalExceptionHandler 转成 400
     */
    public String store(MultipartFile file)
    {
        // 1. 空文件校验
        if (file == null || file.isEmpty())
        {
            throw new IllegalArgumentException("上传文件为空");
        }

        // 2. 大小校验
        if (file.getSize() > MAX_FILE_SIZE)
        {
            throw new IllegalArgumentException("文件大小不能超过 5MB");
        }

        // 3. MIME 类型校验：不采信客户端 Content-Type 就跑，但这一层能挡住绝大部分脚本上传
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase()))
        {
            throw new IllegalArgumentException("仅支持 JPEG / PNG / WEBP 格式的图片");
        }

        // 3.5 魔数校验：Content-Type 是客户端自己填的，改一改就能伪造。
        //     真正靠谱的是看文件头几个字节 —— HTML 文件改成 .jpg、
        //     Content-Type 写成 image/jpeg，照样能传上来。
        //     这里按真实字节判断，认不出的一律拒绝。
        if (!hasImageMagicBytes(file))
        {
            throw new IllegalArgumentException("文件内容不是有效的图片");
        }

        // 4. 从原始文件名提取扩展名，并与白名单再核对一次
        String ext = extractExtension(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(ext))
        {
            // 若原文件名没有合法扩展名，就根据 contentType 兜底
            ext = fallbackExtensionFromContentType(contentType);
        }

        // 5. 组装保存路径：uploads/listings/{yyyy-MM-dd}/{uuid}.{ext}
        String dateFolder = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        Path targetDir = uploadRoot.resolve(dateFolder);
        Path targetFile = targetDir.resolve(filename);

        try
        {
            Files.createDirectories(targetDir);
            // transferTo：MultipartFile 内置方法，把上传的临时文件搬到目标位置
            file.transferTo(targetFile.toFile());
        }
        catch (IOException e)
        {
            log.error("保存上传文件失败: {}", targetFile, e);
            throw new IllegalStateException("保存文件失败", e);
        }

        // 6. 拼接对外 URL
        // WebMvcConfig 里配的是: /uploads/** → file:<上传根目录>/
        // 上传根目录下固定有一层 listings，所以对外前缀是 /uploads/listings/
        String url = "/uploads/listings/" + dateFolder + "/" + filename;
        log.info("文件已保存: {} → {}", file.getOriginalFilename(), url);
        return url;
    }

    /**
     * 按文件头魔数判断是不是真图片
     *
     * 依据（各类图片格式的固定开头字节）：
     *   JPEG  FF D8 FF
     *   PNG   89 50 4E 47 0D 0A 1A 0A
     *   WEBP  52 49 46 46 (RIFF) + 第 8-11 字节 57 45 42 50 (WEBP)
     *
     * 只读前 12 个字节，不用把整个文件读进内存。
     * 读文件流出任何问题都按"不是图片"处理 —— 宁可拒绝，也不要放过一个可疑文件。
     */
    private boolean hasImageMagicBytes(MultipartFile file)
    {
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream())
        {
            read = in.readNBytes(header, 0, header.length);
        }
        catch (IOException e)
        {
            log.warn("读取上传文件头部失败: {}", file.getOriginalFilename(), e);
            return false;
        }

        if (read < 4)
        {
            return false;
        }

        // JPEG: FF D8 FF
        if (unsigned(header[0]) == 0xFF && unsigned(header[1]) == 0xD8 && unsigned(header[2]) == 0xFF)
        {
            return true;
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        boolean png = unsigned(header[0]) == 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G'
                && read >= 8 && unsigned(header[4]) == 0x0D && unsigned(header[5]) == 0x0A
                && unsigned(header[6]) == 0x1A && unsigned(header[7]) == 0x0A;
        if (png)
        {
            return true;
        }

        // WEBP: RIFF....WEBP
        boolean webp = read >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
        return webp;
    }

    /**
     * byte 转无符号整数
     * Java 的 byte 是有符号的（-128~127），直接和 0xFF 比会永远不相等，
     * 必须先按位与掉符号位
     */
    private static int unsigned(byte b)
    {
        return b & 0xFF;
    }

    /**
     * 从文件名中提取扩展名（小写，无点号）
     * "photo.JPG" → "jpg"，"noext" → ""
     */
    private String extractExtension(String filename)
    {
        if (!StringUtils.hasText(filename))
        {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1)
        {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }

    /**
     * 根据 contentType 反推扩展名（当原文件名没扩展名时用）
     */
    private String fallbackExtensionFromContentType(String contentType)
    {
        return switch (contentType.toLowerCase())
        {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new IllegalArgumentException("不支持的图片格式: " + contentType);
        };
    }
}
