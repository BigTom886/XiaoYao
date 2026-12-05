package com.xiaoyao.validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 图片路径校验器的测试（tasks.md T077）
 *
 * 这个校验器挡的是"存进去的图片地址",不是"上传的文件本身"（后者由
 * FileStorageService 的魔数校验负责）。威胁模型是：
 *   客户端绕过上传接口，直接 POST 一个 images 字段，
 *   把外链或 javascript: 伪协议塞进数据库。
 *   之后每有一个访客打开详情页，浏览器就会照着这个地址发请求。
 */
class ImagePathsValidatorTest
{

    private ImagePathsValidator validator;

    @BeforeEach
    void setUp()
    {
        validator = new ImagePathsValidator();
        // 正常流程里由 Bean Validation 调 initialize，把注解上的 max() 注入进来。
        // 单元测试里没有注解实例，用 Mockito 造一个只关心 max() 的假注解
        ValidImagePaths annotation = mock(ValidImagePaths.class);
        when(annotation.max()).thenReturn(5);
        validator.initialize(annotation);
    }

    /* ============ 放行 ============ */

    @Test
    @DisplayName("合法的单张图片放行")
    void acceptsSingleValidPath()
    {
        assertTrue(validator.isValid("/uploads/listings/2026-07-02/abc123.jpg", null));
    }

    @Test
    @DisplayName("多张图片（逗号分隔）放行")
    void acceptsMultipleValidPaths()
    {
        assertTrue(validator.isValid(
                "/uploads/listings/2026-07-02/a.jpg,"
                        + "/uploads/listings/2026-07-02/b.png,"
                        + "/uploads/listings/2026-07-02/c.webp", null));
    }

    @Test
    @DisplayName("扩展名大小写不敏感")
    void acceptsUppercaseExtension()
    {
        assertTrue(validator.isValid("/uploads/listings/2026-07-02/abc.JPG", null));
    }

    @Test
    @DisplayName("null 和空串放行：图片本来就是选填")
    void allowsNullAndBlank()
    {
        assertTrue(validator.isValid(null, null));
        assertTrue(validator.isValid("", null));
        assertTrue(validator.isValid("   ", null));
    }

    /* ============ 拒绝：外链 / 伪协议 ============ */

    @ParameterizedTest(name = "拒绝：{0}")
    @ValueSource(strings = {
            // 外链：每个访客都会向第三方发请求，泄露 IP 和浏览行为
            "https://tracker.example.com/pixel.gif",
            "http://evil.com/x.jpg",
            // 协议相对地址：浏览器会自动补上当前页面的协议，一样会外连
            "//evil.com/x.jpg",
            // 伪协议：目前前端用 el-image 渲染还没事，
            // 但只要有人改成 <a :href>，这就是存储型 XSS
            "javascript:alert(1)",
            "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=",
            // 不是上传目录下的路径
            "/etc/passwd",
            "/uploads/other/a.jpg"
    })
    @DisplayName("外链和伪协议一律拒绝")
    void rejectsExternalAndPseudoPaths(String path)
    {
        assertFalse(validator.isValid(path, null));
    }

    /* ============ 拒绝：路径穿越与畸形路径 ============ */

    @ParameterizedTest(name = "拒绝：{0}")
    @ValueSource(strings = {
            "/uploads/listings/../../etc/passwd",
            "/uploads/listings/2026-07-02/../../secret.jpg",
            // 反斜杠在 Windows 上也是分隔符，前缀检查会失效
            "/uploads/listings\\..\\evil.jpg",
            // 双斜杠
            "/uploads/listings//a.jpg"
    })
    @DisplayName("路径穿越写法被拒绝")
    void rejectsPathTraversal(String path)
    {
        assertFalse(validator.isValid(path, null));
    }

    @ParameterizedTest(name = "拒绝：{0}")
    @ValueSource(strings = {
            "/uploads/listings/2026-07-02/a.gif",   // gif 不在白名单
            "/uploads/listings/2026-07-02/a.svg",   // svg 可以内嵌脚本
            "/uploads/listings/2026-07-02/a.html",  // 直接就是网页
            "/uploads/listings/2026-07-02/a",       // 没有扩展名
            "/uploads/listings/2026-07-02/a."       // 点在最后
    })
    @DisplayName("非白名单扩展名被拒绝（svg 尤其危险，能内嵌脚本）")
    void rejectsDisallowedExtensions(String path)
    {
        assertFalse(validator.isValid(path, null));
    }

    @Test
    @DisplayName("末尾多余逗号被拒绝（脏数据，说明前端拼接有 bug）")
    void rejectsTrailingComma()
    {
        assertFalse(validator.isValid("/uploads/listings/2026-07-02/a.jpg,", null));
    }

    @Test
    @DisplayName("超过 5 张被拒绝")
    void rejectsMoreThanFiveImages()
    {
        String six = String.join(",",
                "/uploads/listings/d/1.jpg", "/uploads/listings/d/2.jpg",
                "/uploads/listings/d/3.jpg", "/uploads/listings/d/4.jpg",
                "/uploads/listings/d/5.jpg", "/uploads/listings/d/6.jpg");

        assertFalse(validator.isValid(six, null));

        String five = String.join(",",
                "/uploads/listings/d/1.jpg", "/uploads/listings/d/2.jpg",
                "/uploads/listings/d/3.jpg", "/uploads/listings/d/4.jpg",
                "/uploads/listings/d/5.jpg");
        assertTrue(validator.isValid(five, null), "5 张应该放行");
    }
}
