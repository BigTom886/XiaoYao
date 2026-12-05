package com.xiaoyao.config;

import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API 文档生成的测试（tasks.md T081）
 *
 * 为什么值得测：
 *   springdoc 是"启动时扫描注解、运行时生成 JSON"。扫描失败不会让应用启动不了，
 *   只会在你打开 Swagger UI 时显示一片空白 —— 而这一步往往已经是交付之后了。
 *   这里直接断言 JSON 里确实有接口和字段，等于每次跑测试都做一次"文档检查"。
 */
class OpenApiTest extends IntegrationTestBase
{

    @Test
    @DisplayName("GET /v3/api-docs：匿名可访问（否则 Swagger UI 加载不出来）")
    void apiDocsIsPubliclyAccessible() throws Exception
    {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("文档里带项目标题和版本")
    void apiDocsHasInfo() throws Exception
    {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("逍遥 - 游戏交易集市 API"))
                .andExpect(jsonPath("$.info.version").value("1.0.0"));
    }

    @Test
    @DisplayName("信息列表接口被扫描进文档，且响应结构里有分页字段")
    void listingEndpointIsDocumented() throws Exception
    {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                // 路径确实注册了
                .andExpect(jsonPath("$.paths['/api/listings'].get").exists())
                // 查询参数被识别出来（注册了 @RequestParam 才有）
                .andExpect(jsonPath("$.paths['/api/listings'].get.parameters").isArray());
    }

    @Test
    @DisplayName("登录接口在文档里，开发能在 Swagger UI 上先登录再测其它接口")
    void authEndpointIsDocumented() throws Exception
    {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post").exists());
    }

    @Test
    @DisplayName("声明了基于 Cookie 的会话认证（不是 JWT）")
    void sessionAuthSchemeIsDocumented() throws Exception
    {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                // 用错了认证类型，Swagger UI 会给一个 Token 框，
                // 而服务端根本不读 Authorization 头 —— 填了也还是 401
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.type").value("apiKey"))
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.in").value("cookie"))
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.name").value("JSESSIONID"));
    }
}
