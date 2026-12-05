package com.xiaoyao.controller;

import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 输入校验的端到端测试（tasks.md T077）
 *
 * 为什么校验器已经单测过了，还要在这里再测一遍：
 *   自定义校验器写对了，和"它真的被 @Valid 触发了"是两件事。
 *   少写一个 @Valid、或者注解放错了字段，单元测试照样全绿，
 *   接口却会照单全收。这一层测的就是"接线接上没有"。
 *
 * 这些用例直接打真实接口，覆盖 ListingRequest 和 RegisterRequest 两条入口。
 */
class ValidationIntegrationTest extends IntegrationTestBase
{

    /**
     * 构造一份合法的最小请求体，各用例在此基础上改坏某一项
     */
    private Map<String, Object> validListingBody(Long categoryId)
    {
        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("categoryId", categoryId);
        body.put("title", "测试标题");
        body.put("description", "一条足够长的测试描述");
        body.put("price", 100);
        body.put("contact", "qq-13579");
        return body;
    }

    /* ============ 联系方式 ============ */

    @Test
    @DisplayName("发布信息：联系方式含 HTML 标签 → 400")
    void rejectsHtmlInListingContact() throws Exception
    {
        User user = createUser("val_contact_user");
        Category category = createCategory("校验分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("contact", "<script>alert(1)</script>");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                // 项目约定：业务校验错误也是 HTTP 200，看 body.code
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("联系方式")));
    }

    @Test
    @DisplayName("注册：联系方式含 HTML 标签 → 400（注册入口也得堵住）")
    void rejectsHtmlInRegisterContact() throws Exception
    {
        Map<String, Object> body = new HashMap<>();
        body.put("username", "val_register_user");
        body.put("password", "password123");
        body.put("contact", "<img src=x onerror=alert(1)>");

        mockMvc.perform(post("/api/auth/register")
                        // 注册接口按 IP 限流；给个独立 IP，免得和其它测试共享配额
                        .header("X-Forwarded-For", "10.1.0.9")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("正常的联系方式可以发布成功（校验器没有误伤）")
    void acceptsNormalContact() throws Exception
    {
        User user = createUser("val_ok_user");
        Category category = createCategory("正常分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("contact", "QQ: 123456789");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    /* ============ 图片路径 ============ */

    @Test
    @DisplayName("发布信息：images 塞外链 → 400（防止把访客 IP 送给第三方）")
    void rejectsExternalImageUrl() throws Exception
    {
        User user = createUser("val_img_user");
        Category category = createCategory("图片分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("images", "https://tracker.example.com/pixel.gif");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("图片")));
    }

    @Test
    @DisplayName("发布信息：images 用 javascript: 伪协议 → 400")
    void rejectsJavascriptImageUrl() throws Exception
    {
        User user = createUser("val_js_user");
        Category category = createCategory("伪协议分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("images", "javascript:alert(1)");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("发布信息：合法的本站图片路径 → 成功，响应里是数组")
    void acceptsOwnUploadedImages() throws Exception
    {
        User user = createUser("val_img_ok_user");
        Category category = createCategory("合法图片分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("images",
                "/uploads/listings/2026-07-02/a.jpg,/uploads/listings/2026-07-02/b.png");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.images").isArray())
                .andExpect(jsonPath("$.data.images.length()").value(2));
    }

    /* ============ 常规校验仍然生效（回归） ============ */

    @Test
    @DisplayName("原有校验没被破坏：标题过短仍然 400")
    void stillRejectsShortTitle() throws Exception
    {
        User user = createUser("val_title_user");
        Category category = createCategory("标题分类");
        MockHttpSession session = loginAs(user.getUsername(), "password123");

        Map<String, Object> body = validListingBody(category.getId());
        body.put("title", "短");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }
}
