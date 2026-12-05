package com.xiaoyao.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UploadPaths 单元测试
 *
 * 这个类的职责只有一个：把"上传目录"解析成一个<b>与进程工作目录无关</b>的绝对路径。
 * 它修的是一个真实发生过的线上问题 —— 从 IDE 启动后端时进程工作目录是项目根目录，
 * 于是图片写到 A 却从 B 读，页面全是破图，而接口响应看起来完全正常。
 *
 * 所以这里的断言要死死盯住两件事：
 *   1. 解析结果落在<b>后端模块目录</b>下（含 pom.xml 的那一层）
 *   2. "/uploads/**" 静态映射的目录 和 "写文件"的目录 是同一棵子树
 */
class UploadPathsTest
{

    @Test
    @DisplayName("模块目录：定位到含 pom.xml 的后端模块，而不是别的什么目录")
    void moduleDirIsBackendModule()
    {
        Path module = UploadPaths.moduleDir();

        assertTrue(Files.isRegularFile(module.resolve("pom.xml")),
                "模块目录下必须有 pom.xml，实际: " + module);
        assertEquals("backend", module.getFileName().toString(),
                "本项目的后端模块目录就是 backend/，实际: " + module);
    }

    @Test
    @DisplayName("上传根目录：落在 <后端模块>/uploads 下")
    void uploadsRootUnderModule()
    {
        Path module = UploadPaths.moduleDir();
        Path uploads = UploadPaths.uploadsRoot();

        assertEquals(module.resolve("uploads"), uploads,
                "上传根目录必须是 <后端模块>/uploads");
    }

    @Test
    @DisplayName("上传路径：相对路径相对于上传根目录解析，默认得到 listings 子目录")
    void relativePathResolvedFromUploadsRoot()
    {
        Path uploads = UploadPaths.uploadsRoot();

        assertEquals(uploads.resolve("listings"), UploadPaths.resolveUploadRoot("listings"),
                "相对路径应相对于上传根目录");
        assertEquals(uploads.resolve("listings"), UploadPaths.resolveUploadRoot(null),
                "配置为空时默认用 listings");
        assertEquals(uploads.resolve("listings"), UploadPaths.resolveUploadRoot("  "),
                "配置为空白字符时同样默认用 listings");
    }

    @Test
    @DisplayName("上传路径：绝对路径原样使用，不被拼到模块目录后面")
    void absolutePathKeptAsIs()
    {
        Path absolute = Path.of(System.getProperty("java.io.tmpdir")).resolve("xiaoyao-upload-test");

        assertEquals(absolute.normalize(), UploadPaths.resolveUploadRoot(absolute.toString()),
                "绝对路径必须原样使用 —— 测试环境靠它把文件写到 target/ 下");
    }

    @Test
    @DisplayName("静态映射目录与写文件目录同源：listings 一定在 uploads 根目录之下")
    void listingsDirIsUnderUploadsRoot()
    {
        Path listings = UploadPaths.resolveUploadRoot("listings");

        assertTrue(listings.startsWith(UploadPaths.uploadsRoot()),
                "写文件的目录必须被 /uploads/** 的静态映射覆盖，否则就是破图。实际: " + listings);
    }
}
