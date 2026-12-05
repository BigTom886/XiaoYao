package com.xiaoyao.config;

import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 安全响应头测试（tasks.md T078）
 *
 * 为什么要专门测：
 *   这些头是"默认就行"的东西 —— 平时没人看，
 *   但只要哪次重构把 .headers(...) 整段删掉、或者在它前面加了别的配置把链打断，
 *   浏览器端的防护就悄无声息地没了，接口本身却一切正常。
 *   测试把它们钉死，删了就会红。
 *
 * 用 GET /api/listings 来验证：它是匿名可访问的，
 * 不涉及登录，测的就是过滤器链本身的行为。
 */
class SecurityHeadersTest extends IntegrationTestBase
{

    @Test
    @DisplayName("响应带 X-Content-Type-Options: nosniff（禁止浏览器猜 MIME 类型）")
    void hasContentTypeOptionsHeader() throws Exception
    {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName("响应带 X-Frame-Options: DENY（防点击劫持）")
    void hasFrameOptionsHeader() throws Exception
    {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    @DisplayName("响应带 Referrer-Policy: no-referrer（不把 URL 泄露给第三方）")
    void hasReferrerPolicyHeader() throws Exception
    {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test
    @DisplayName("响应带 Permissions-Policy，且关掉了摄像头/麦克风/定位")
    void hasPermissionsPolicyHeader() throws Exception
    {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(header().string("Permissions-Policy",
                        org.hamcrest.Matchers.allOf(
                                org.hamcrest.Matchers.containsString("camera=()"),
                                org.hamcrest.Matchers.containsString("microphone=()"),
                                org.hamcrest.Matchers.containsString("geolocation=()"))));
    }

    @Test
    @DisplayName("CSP 禁止外链脚本、禁止 object 标签、禁止被 iframe 嵌套")
    void hasContentSecurityPolicy() throws Exception
    {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy",
                        org.hamcrest.Matchers.allOf(
                                // 核心：脚本只允许同源，第三方 CDN 被投毒也执行不了
                                org.hamcrest.Matchers.containsString("script-src 'self'"),
                                // <object>/<embed> 是绕过 CSP 的常见通道，直接禁掉
                                org.hamcrest.Matchers.containsString("object-src 'none'"),
                                // CSP 层的防嵌套，和 X-Frame-Options 双保险
                                org.hamcrest.Matchers.containsString("frame-ancestors 'none'"))));
    }

    @Test
    @DisplayName("未登录访问受保护接口：401 的同时也带安全头")
    void unauthenticatedResponseStillHasHeaders() throws Exception
    {
        // 安全头由 HeaderWriterFilter 写入，位置在认证过滤器之前，
        // 所以即便是 401，也应该带齐这些头 —— 否则错误页就成了漏网之鱼
        mockMvc.perform(get("/api/listings/my"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }
}
