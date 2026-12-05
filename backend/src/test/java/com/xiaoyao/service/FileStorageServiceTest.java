package com.xiaoyao.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FileStorageService 单元测试
 *
 * 这是个纯单元测试：不启动 Spring 容器，直接 new 出服务对象，
 * 用反射把上传目录指向 JUnit 提供的临时目录（@TempDir），测试完自动清理。
 *
 * 覆盖：图片类型白名单、5MB 大小上限、空文件、非法文件拒绝、
 * 文件名路径穿越防护、扩展名兜底逻辑。
 */
class FileStorageServiceTest
{

    /**
     * @TempDir：JUnit 5 提供的临时目录，测试结束后自动删除
     */
    @TempDir
    Path tempDir;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp()
    {
        fileStorageService = new FileStorageService();
        // configuredUploadRoot 是通过 @Value 注入的私有字段，单元测试里手动塞进去。
        // 塞绝对路径：UploadPaths.resolveUploadRoot 对绝对路径原样使用，
        // 于是临时目录就是最终的上传目录（init() 会把它解析到 uploadRoot 字段）
        ReflectionTestUtils.setField(fileStorageService, "configuredUploadRoot", tempDir.toString());
        // 手动触发 @PostConstruct 逻辑，确保临时目录存在
        fileStorageService.init();
    }

    /**
     * 造一个指定类型与大小的上传文件
     *
     * 里面填的是真实图片文件头 —— 因为 FileStorageService 现在会读魔数判断
     * "这到底是不是图片"（客户端自报的 contentType 可以随便伪造）。
     * 用一堆 0 字节造出来的"假 PNG"会被正确拒绝，测不出正常路径。
     */
    private MultipartFile mockFile(String originalName, String contentType, int size)
    {
        return new MockMultipartFile(
                "files",
                originalName,
                contentType,
                withMagicBytes(contentType, size));
    }

    /**
     * 生成 size 字节的内容，开头写入对应格式的真实魔数
     *
     * size 太小时只写到能写下的部分 —— 这种反常输入正好用来测"文件头不全"的拒绝逻辑。
     */
    private byte[] withMagicBytes(String contentType, int size)
    {
        byte[] content = new byte[size];
        if (contentType == null || size == 0)
        {
            return content;
        }

        byte[] header = switch (contentType.toLowerCase())
        {
            // JPEG: FF D8 FF
            case "image/jpeg" -> new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
            // PNG: 89 50 4E 47 0D 0A 1A 0A
            case "image/png" -> new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
            // WEBP: "RIFF" + 4 字节长度 + "WEBP"
            case "image/webp" -> new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
            default -> new byte[0];
        };

        System.arraycopy(header, 0, content, 0, Math.min(header.length, size));
        return content;
    }

    /**
     * 造一个"声称是图片、内容其实是文本"的文件 —— 典型的伪装上传
     */
    private MultipartFile disguisedFile(String originalName, String declaredType, String actualContent)
    {
        return new MockMultipartFile("files", originalName, declaredType,
                actualContent.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /* ============ 正常路径 ============ */

    @Test
    @DisplayName("保存 PNG：返回可访问的 URL，文件确实落盘")
    void storeValidPng()
    {
        MultipartFile file = mockFile("photo.png", "image/png", 128);

        String url = fileStorageService.store(file);

        assertTrue(url.startsWith("/uploads/listings/"), "URL 应以 /uploads/listings/ 开头，实际: " + url);
        assertTrue(url.endsWith(".png"), "扩展名应为 png，实际: " + url);

        // 文件名部分 = 日期目录/uuid.ext，取出来验证真的存在于磁盘上
        String relative = url.substring("/uploads/listings/".length());
        Path saved = tempDir.resolve(relative);
        assertTrue(Files.exists(saved), "文件应已落盘: " + saved);
    }

    @Test
    @DisplayName("保存 JPEG：扩展名为 jpg")
    void storeValidJpeg()
    {
        String url = fileStorageService.store(mockFile("photo.jpg", "image/jpeg", 128));
        assertTrue(url.endsWith(".jpg"), "实际: " + url);
    }

    @Test
    @DisplayName("保存 WEBP：扩展名为 webp")
    void storeValidWebp()
    {
        String url = fileStorageService.store(mockFile("photo.webp", "image/webp", 128));
        assertTrue(url.endsWith(".webp"), "实际: " + url);
    }

    @Test
    @DisplayName("同一次上传两张不同文件，文件名互不相同（UUID 防覆盖）")
    void storeGeneratesUniqueNames()
    {
        String url1 = fileStorageService.store(mockFile("same.png", "image/png", 16));
        String url2 = fileStorageService.store(mockFile("same.png", "image/png", 16));

        assertFalse(url1.equals(url2), "两次上传不应写到同一个文件");
    }

    /* ============ 类型校验 ============ */

    @Test
    @DisplayName("拒绝非图片类型（如 PDF）")
    void rejectsNonImageContentType()
    {
        MultipartFile file = mockFile("doc.pdf", "application/pdf", 128);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.store(file));
        assertTrue(e.getMessage().contains("JPEG"));
    }

    @Test
    @DisplayName("拒绝 contentType 为空的文件")
    void rejectsNullContentType()
    {
        MultipartFile file = new MockMultipartFile("files", "noext", null, new byte[16]);

        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(file));
    }

    @Test
    @DisplayName("原文件名扩展名非法时，按 contentType 兜底保存为合法扩展名")
    void fallsBackToContentTypeExtension()
    {
        // 文件名叫 .exe，但 contentType 声称是 png —— 不应生成 .exe 文件
        String url = fileStorageService.store(mockFile("malware.exe", "image/png", 128));

        assertTrue(url.endsWith(".png"), "应回退为 png，实际: " + url);
        assertFalse(url.contains(".exe"), "不应保留 .exe 扩展名");
    }

    /* ============ 大小与空文件校验 ============ */

    @Test
    @DisplayName("拒绝超过 5MB 的文件")
    void rejectsOversizedFile()
    {
        int tooBig = 5 * 1024 * 1024 + 1;
        MultipartFile file = mockFile("big.png", "image/png", tooBig);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.store(file));
        assertTrue(e.getMessage().contains("5MB"));
    }

    @Test
    @DisplayName("刚好 5MB 的文件允许通过")
    void acceptsFileAtSizeLimit()
    {
        int exactly = 5 * 1024 * 1024;
        MultipartFile file = mockFile("limit.png", "image/png", exactly);

        assertDoesNotThrow(() -> fileStorageService.store(file));
    }

    @Test
    @DisplayName("拒绝空文件")
    void rejectsEmptyFile()
    {
        MultipartFile file = mockFile("empty.png", "image/png", 0);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.store(file));
        assertTrue(e.getMessage().contains("为空"));
    }

    @Test
    @DisplayName("拒绝 null 文件")
    void rejectsNullFile()
    {
        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(null));
    }

    /* ============ 魔数校验（T077：挡住伪装成图片的文件） ============ */

    @Test
    @DisplayName("拒绝把 HTML 文件伪装成 PNG 上传")
    void rejectsHtmlDisguisedAsPng()
    {
        MultipartFile file = disguisedFile("evil.png", "image/png",
                "<html><body><script>alert(document.cookie)</script></body></html>");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.store(file));
        assertTrue(e.getMessage().contains("图片"), "应提示内容不是有效图片，实际: " + e.getMessage());
    }

    @Test
    @DisplayName("拒绝把 shell 脚本伪装成 JPEG 上传")
    void rejectsScriptDisguisedAsJpeg()
    {
        MultipartFile file = disguisedFile("shell.jpg", "image/jpeg", "#!/bin/sh\nrm -rf /\n");

        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(file));
    }

    @Test
    @DisplayName("JPEG 头只有前两个字节匹配时也拒绝（必须 FF D8 FF 三个字节都对）")
    void rejectsTruncatedJpegHeader()
    {
        // 只有 FF D8，第三个字节是 00 —— 不是合法的 JPEG 开头
        byte[] content = new byte[64];
        content[0] = (byte) 0xFF;
        content[1] = (byte) 0xD8;

        MultipartFile file = new MockMultipartFile("files", "half.jpg", "image/jpeg", content);

        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(file));
    }

    @Test
    @DisplayName("RIFF 开头但不是 WEBP 的（比如 WAV 音频）会被拒绝")
    void rejectsRiffThatIsNotWebp()
    {
        // "RIFF" + 长度 + "WAVE" —— 这是 wav 音频，不是图片
        byte[] content = "RIFF\u0000\u0000\u0000\u0000WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        MultipartFile file = new MockMultipartFile("files", "sound.webp", "image/webp", content);

        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(file));
    }

    @Test
    @DisplayName("只有 3 个字节的文件不会被当成图片（文件头不完整）")
    void rejectsTooShortFile()
    {
        MultipartFile file = new MockMultipartFile("files", "tiny.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N'});

        assertThrows(IllegalArgumentException.class, () -> fileStorageService.store(file));
    }

    /* ============ 路径穿越防护 ============ */

    @Test
    @DisplayName("文件名含路径穿越字符时，仍被重命名到上传目录内")
    void neutralizesPathTraversalInFilename()
    {
        String url = fileStorageService.store(mockFile("../../evil.png", "image/png", 16));

        // URL 里不应出现 .. 片段
        assertFalse(url.contains(".."), "URL 中不应保留路径穿越片段，实际: " + url);

        // 且最终文件确实落在上传目录内
        String relative = url.substring("/uploads/listings/".length());
        Path saved = tempDir.resolve(relative).normalize();
        assertTrue(saved.startsWith(tempDir), "文件必须落在上传目录内，实际: " + saved);
        assertTrue(Files.exists(saved));
    }

    @Test
    @DisplayName("文件名带绝对路径时，同样被重命名")
    void neutralizesAbsolutePathInFilename() throws IOException
    {
        String url = fileStorageService.store(mockFile("C:\\Windows\\evil.png", "image/png", 16));

        assertFalse(url.contains("Windows"), "不应保留原始路径，实际: " + url);
        assertTrue(url.startsWith("/uploads/listings/"));
    }
}
