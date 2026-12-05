package com.xiaoyao.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ListingController 集成测试
 *
 * 验证 API 契约：URL、请求/响应格式、状态码使用。
 *
 * 注意本项目的错误响应约定：
 *   业务错误（参数错误、无权限、未找到）由 GlobalExceptionHandler / Controller 兜底，
 *   统一以 HTTP 200 + body.code=4xx 的形式返回，前端按 body.code 判断成败；
 *   只有 Spring Security 过滤器链拦下的认证/授权失败才是真正的 HTTP 401/403。
 *   所以断言时，业务场景看 jsonPath("$.code")，安全场景看 HTTP 状态码。
 */
class ListingControllerTest extends IntegrationTestBase
{

    /**
     * 构造发布信息的请求体
     */
    private Map<String, Object> createBody(Long categoryId, String title)
    {
        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("categoryId", categoryId);
        body.put("title", title);
        body.put("description", "一条用于测试的详细描述");
        body.put("price", new BigDecimal("120.50"));
        body.put("contact", "qq-13579");
        return body;
    }

    /* ============ 公开列表 ============ */

    @Test
    @DisplayName("GET /api/listings：返回分页结构，公开可访问")
    void listReturnsPagedResult()
    throws Exception
    {
        User user = createUser("ctrl_list_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "公开信息", user.getId(), 1);

        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records").isArray())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.current").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.records[0].title").value("公开信息"));
    }

    @Test
    @DisplayName("GET /api/listings：每条都带上分类名和发布者昵称")
    void listIncludesCategoryNameAndPublisherNickname()
    throws Exception
    {
        User user = createUser("ctrl_enrich_user");
        Category category = createCategory("宠物装备");
        createListing(1, category.getId(), "带分类名的信息", user.getId(), 1);

        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].categoryName").value("宠物装备"))
                .andExpect(jsonPath("$.data.records[0].userNickname").value("ctrl_enrich_user的昵称"))
                // images 是解析好的数组，不是逗号分隔的字符串
                .andExpect(jsonPath("$.data.records[0].images").isArray());
    }

    @Test
    @DisplayName("GET /api/listings：公开列表不返回联系方式")
    void listOmitsContact()
    throws Exception
    {
        User user = createUser("ctrl_contact_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "有联系方式的信息", user.getId(), 1);

        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                // 整个字段都不该出现（不是 null，是没有这个键）
                .andExpect(jsonPath("$.data.records[0].contact").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/listings/my：本人可见联系方式")
    void myListingsIncludesContact()
    throws Exception
    {
        User user = createUser("ctrl_mycontact_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "我的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_mycontact_user", "password123");

        mockMvc.perform(get("/api/listings/my").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].contact").value("qq-123456"));
    }

    @Test
    @DisplayName("GET /api/listings：type 筛选生效")
    void listFiltersByType()
    throws Exception
    {
        User user = createUser("ctrl_type_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "售卖", user.getId(), 1);
        createListing(2, category.getId(), "求购", user.getId(), 1);

        mockMvc.perform(get("/api/listings").param("type", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].title").value("售卖"));
    }

    @Test
    @DisplayName("GET /api/listings：categoryId 筛选生效")
    void listFiltersByCategory()
    throws Exception
    {
        User user = createUser("ctrl_cat_user");
        Category catA = createCategory("装备");
        Category catB = createCategory("丹药");
        createListing(1, catA.getId(), "装备类", user.getId(), 1);
        createListing(1, catB.getId(), "丹药类", user.getId(), 1);

        mockMvc.perform(get("/api/listings").param("categoryId", String.valueOf(catA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].title").value("装备类"));
    }

    @Test
    @DisplayName("GET /api/listings：keyword 搜索生效")
    void listSearchesByKeyword()
    throws Exception
    {
        User user = createUser("ctrl_kw_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "出售宝石", user.getId(), 1);
        createListing(1, category.getId(), "出售武器", user.getId(), 1);

        mockMvc.perform(get("/api/listings").param("keyword", "宝石"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].title").value("出售宝石"));
    }

    @Test
    @DisplayName("GET /api/listings：分页参数生效")
    void listHonoursPagingParams()
    throws Exception
    {
        User user = createUser("ctrl_page_user");
        Category category = createCategory("装备");
        for (int i = 1; i <= 5; i++)
        {
            createListing(1, category.getId(), "第" + i + "条", user.getId(), 1);
        }

        mockMvc.perform(get("/api/listings").param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.current").value(2))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.pages").value(3))
                .andExpect(jsonPath("$.data.records.length()").value(2));
    }

    @Test
    @DisplayName("GET /api/listings：无匹配结果时返回空列表而不是报错")
    void listReturnsEmptyWhenNoMatch()
    throws Exception
    {
        mockMvc.perform(get("/api/listings").param("keyword", "绝不可能出现的关键词"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records").isEmpty());
    }

    /* ============ 详情 ============ */

    @Test
    @DisplayName("GET /api/listings/{id}：返回详情，含分类名、发布者昵称、图片数组")
    void detailReturnsEnrichedData()
    throws Exception
    {
        User user = createUser("ctrl_detail_user");
        user.setNickname("逍遥玩家");
        userMapper.updateById(user);

        Category category = createCategory("宠物装备");
        Listing listing = createListing(1, category.getId(), "出售极品凤凰", user.getId(), 1);
        listing.setImages("/uploads/listings/a.jpg,/uploads/listings/b.jpg");
        listing.setDescription("满级凤凰，技能全满");
        listingMapper.updateById(listing);

        mockMvc.perform(get("/api/listings/" + listing.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(listing.getId()))
                .andExpect(jsonPath("$.data.title").value("出售极品凤凰"))
                .andExpect(jsonPath("$.data.description").value("满级凤凰，技能全满"))
                .andExpect(jsonPath("$.data.categoryName").value("宠物装备"))
                .andExpect(jsonPath("$.data.userNickname").value("逍遥玩家"))
                .andExpect(jsonPath("$.data.contact").value("qq-123456"))
                .andExpect(jsonPath("$.data.price").value(100.00))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.images[0]").value("/uploads/listings/a.jpg"));
    }

    @Test
    @DisplayName("GET /api/listings/{id}：不存在时返回 code=404")
    void detailReturns404WhenMissing()
    throws Exception
    {
        mockMvc.perform(get("/api/listings/999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/listings/{id}：已删除的信息不可见，返回 code=404")
    void detailReturns404WhenDeleted()
    throws Exception
    {
        User user = createUser("ctrl_deleted_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "已删除", user.getId(), 0);

        mockMvc.perform(get("/api/listings/" + listing.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @DisplayName("GET /api/listings/{id}：id 非数字时返回 code=400（而不是笼统的 500）")
    void detailRejectsNonNumericId()
    throws Exception
    {
        mockMvc.perform(get("/api/listings/abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    /* ============ 发布（需认证） ============ */

    @Test
    @DisplayName("POST /api/listings：未登录时返回 HTTP 401")
    void createRequiresAuthentication()
    throws Exception
    {
        createUser("ctrl_unauth_user");
        Category category = createCategory("装备");

        mockMvc.perform(post("/api/listings")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(category.getId(), "未登录发布"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("POST /api/listings：登录后发布成功")
    void createSucceedsWhenAuthenticated()
    throws Exception
    {
        User user = createUser("ctrl_create_user", "password123", 0);
        Category category = createCategory("装备");
        MockHttpSession session = loginAs("ctrl_create_user", "password123");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(category.getId(), "登录后发布"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("发布成功"))
                .andExpect(jsonPath("$.data.title").value("登录后发布"))
                .andExpect(jsonPath("$.data.userId").value(user.getId()))
                .andExpect(jsonPath("$.data.status").value(1));
    }

    @Test
    @DisplayName("POST /api/listings：字段校验失败时返回 code=400")
    void createRejectsInvalidPayload()
    throws Exception
    {
        createUser("ctrl_invalid_user", "password123", 0);
        Category category = createCategory("装备");
        MockHttpSession session = loginAs("ctrl_invalid_user", "password123");

        Map<String, Object> body = createBody(category.getId(), "短");
        body.put("description", "太短");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /api/listings：分类不存在时返回 code=400")
    void createRejectsUnknownCategory()
    throws Exception
    {
        createUser("ctrl_badcat_user", "password123", 0);
        MockHttpSession session = loginAs("ctrl_badcat_user", "password123");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(999999L, "分类不存在"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("POST /api/listings：请求体 JSON 损坏时返回 code=400")
    void createRejectsMalformedJson()
    throws Exception
    {
        createUser("ctrl_badjson_user", "password123", 0);
        MockHttpSession session = loginAs("ctrl_badjson_user", "password123");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content("{ this is not valid json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    /* ============ 我的信息（需认证） ============ */

    @Test
    @DisplayName("GET /api/listings/my：未登录时返回 HTTP 401")
    void myListingsRequiresAuthentication()
    throws Exception
    {
        mockMvc.perform(get("/api/listings/my"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("GET /api/listings/my：登录后只返回自己的信息")
    void myListingsReturnsOwnListings()
    throws Exception
    {
        User me = createUser("ctrl_my_user", "password123", 0);
        User other = createUser("ctrl_other_user", "password123", 0);
        Category category = createCategory("装备");

        createListing(1, category.getId(), "我的信息", me.getId(), 1);
        createListing(1, category.getId(), "别人的信息", other.getId(), 1);

        MockHttpSession session = loginAs("ctrl_my_user", "password123");

        mockMvc.perform(get("/api/listings/my").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].title").value("我的信息"));
    }

    /* ============ 删除（需认证 + 所有权） ============ */

    @Test
    @DisplayName("DELETE /api/listings/{id}：未登录时返回 HTTP 401")
    void deleteRequiresAuthentication()
    throws Exception
    {
        User user = createUser("ctrl_del_unauth");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "信息", user.getId(), 1);

        mockMvc.perform(delete("/api/listings/" + listing.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("DELETE /api/listings/{id}：作者本人删除成功")
    void deleteSucceedsForAuthor()
    throws Exception
    {
        User user = createUser("ctrl_del_user", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "我的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_del_user", "password123");

        mockMvc.perform(delete("/api/listings/" + listing.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("删除成功"));

        // 软删除：行还在，但状态为 0
        Listing stored = listingMapper.selectById(listing.getId());
        org.junit.jupiter.api.Assertions.assertEquals(0, stored.getStatus());
    }

    @Test
    @DisplayName("DELETE /api/listings/{id}：删除他人信息返回 code=403")
    void deleteRejectsNonAuthor()
    throws Exception
    {
        User owner = createUser("ctrl_owner", "password123", 0);
        createUser("ctrl_attacker", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        MockHttpSession session = loginAs("ctrl_attacker", "password123");

        mockMvc.perform(delete("/api/listings/" + listing.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        // 状态未被改动
        org.junit.jupiter.api.Assertions.assertEquals(1,
                listingMapper.selectById(listing.getId()).getStatus());
    }

    /* ============ 已售出 / 重新上架（需认证 + 所有权） ============ */

    @Test
    @DisplayName("PUT /api/listings/{id}/sold：未登录时返回 HTTP 401")
    void markSoldRequiresAuthentication()
    throws Exception
    {
        User user = createUser("ctrl_sold_unauth");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "信息", user.getId(), 1);

        mockMvc.perform(put("/api/listings/" + listing.getId() + "/sold"))
                .andExpect(status().isUnauthorized());

        org.junit.jupiter.api.Assertions.assertEquals(1,
                listingMapper.selectById(listing.getId()).getStatus());
    }

    @Test
    @DisplayName("PUT /api/listings/{id}/sold：作者标记成功，公开列表消失但详情仍可访问")
    void markSoldSucceedsForAuthor()
    throws Exception
    {
        User user = createUser("ctrl_sold_user", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "待售出", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_sold_user", "password123");

        mockMvc.perform(put("/api/listings/" + listing.getId() + "/sold").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("已标记为已售出"))
                .andExpect(jsonPath("$.data.status").value(3))
                .andExpect(jsonPath("$.data.soldTime").exists());

        // 公开列表只看得到在售的，已售出的被筛掉
        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.data.total").value(0));

        // 但详情页还活着：从收藏夹或历史链接点进来不能 404
        mockMvc.perform(get("/api/listings/" + listing.getId()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(3))
                .andExpect(jsonPath("$.data.soldTime").exists());

        // 作者在"我的信息"里仍能看到它
        mockMvc.perform(get("/api/listings/my").session(session))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].status").value(3));
    }

    @Test
    @DisplayName("PUT /api/listings/{id}/sold：非作者返回 code=403，状态不变")
    void markSoldRejectsNonAuthor()
    throws Exception
    {
        User owner = createUser("ctrl_sold_owner", "password123", 0);
        createUser("ctrl_sold_attacker", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);
        MockHttpSession session = loginAs("ctrl_sold_attacker", "password123");

        mockMvc.perform(put("/api/listings/" + listing.getId() + "/sold").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        org.junit.jupiter.api.Assertions.assertEquals(1,
                listingMapper.selectById(listing.getId()).getStatus());
    }

    @Test
    @DisplayName("PUT /api/listings/{id}/sold：已隐藏的信息不能标记，返回 code=400")
    void markSoldRejectsHiddenListing()
    throws Exception
    {
        User user = createUser("ctrl_sold_hidden", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "被隐藏的信息", user.getId(), 2);
        MockHttpSession session = loginAs("ctrl_sold_hidden", "password123");

        mockMvc.perform(put("/api/listings/" + listing.getId() + "/sold").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("DELETE /api/listings/{id}/sold：重新上架成功，清空 soldTime 并回到公开列表")
    void unmarkSoldRestoresListing()
    throws Exception
    {
        User user = createUser("ctrl_unsold_user", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "先售出再上架", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_unsold_user", "password123");

        mockMvc.perform(put("/api/listings/" + listing.getId() + "/sold").session(session))
                .andExpect(jsonPath("$.data.status").value(3));

        mockMvc.perform(delete("/api/listings/" + listing.getId() + "/sold").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("已重新上架"))
                .andExpect(jsonPath("$.data.status").value(1));

        org.junit.jupiter.api.Assertions.assertNull(
                listingMapper.selectById(listing.getId()).getSoldTime());

        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    /* ============ 编辑（需认证 + 所有权） ============ */

    @Test
    @DisplayName("PUT /api/listings/{id}：未登录时返回 HTTP 401")
    void updateRequiresAuthentication()
    throws Exception
    {
        User user = createUser("ctrl_upd_unauth");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "信息", user.getId(), 1);

        mockMvc.perform(put("/api/listings/" + listing.getId())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(category.getId(), "未登录尝试"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("PUT /api/listings/{id}：作者本人编辑成功，响应结构与列表一致")
    void updateSucceedsForAuthor()
    throws Exception
    {
        User user = createUser("ctrl_upd_user", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "原标题", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_upd_user", "password123");

        Map<String, Object> body = createBody(category.getId(), "改过的标题");
        body.put("images", "/uploads/listings/a.jpg,/uploads/listings/b.jpg");

        mockMvc.perform(put("/api/listings/" + listing.getId())
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("保存成功"))
                .andExpect(jsonPath("$.data.id").value(listing.getId()))
                .andExpect(jsonPath("$.data.title").value("改过的标题"))
                .andExpect(jsonPath("$.data.categoryName").value("装备"))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                // 本人编辑，联系方式应回填（和"我的发布"一致）
                .andExpect(jsonPath("$.data.contact").value("qq-13579"));
    }

    @Test
    @DisplayName("PUT /api/listings/{id}：编辑他人信息返回 code=403，且内容不变")
    void updateRejectsNonAuthor()
    throws Exception
    {
        User owner = createUser("ctrl_upd_owner", "password123", 0);
        createUser("ctrl_upd_attacker", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        MockHttpSession session = loginAs("ctrl_upd_attacker", "password123");

        mockMvc.perform(put("/api/listings/" + listing.getId())
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(category.getId(), "越权修改"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        org.junit.jupiter.api.Assertions.assertEquals("别人的信息",
                listingMapper.selectById(listing.getId()).getTitle());
    }

    @Test
    @DisplayName("PUT /api/listings/{id}：字段校验失败时返回 code=400")
    void updateRejectsInvalidPayload()
    throws Exception
    {
        User user = createUser("ctrl_upd_invalid", "password123", 0);
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "原标题", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_upd_invalid", "password123");

        Map<String, Object> body = createBody(category.getId(), "短");
        body.put("description", "太短");

        mockMvc.perform(put("/api/listings/" + listing.getId())
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("PUT /api/listings/{id}：信息不存在时返回 code=400")
    void updateRejectsMissingListing()
    throws Exception
    {
        createUser("ctrl_upd_missing", "password123", 0);
        Category category = createCategory("装备");
        MockHttpSession session = loginAs("ctrl_upd_missing", "password123");

        mockMvc.perform(put("/api/listings/999999")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(createBody(category.getId(), "改不存在的东西"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    /* ============ 浏览量 ============ */

    @Test
    @DisplayName("POST /api/listings/{id}/view：游客也能计数，浏览量 +1")
    void viewIncrementsViewCountForAnonymous()
    throws Exception
    {
        User user = createUser("ctrl_view_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "被浏览的信息", user.getId(), 1);

        // 不带 session —— 游客浏览也必须能计数（SecurityConfig 里显式放行了这条 POST）
        mockMvc.perform(post("/api/listings/" + listing.getId() + "/view"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(1));

        org.junit.jupiter.api.Assertions.assertEquals(1,
                listingMapper.selectById(listing.getId()).getViewCount());
    }

    @Test
    @DisplayName("POST /api/listings/{id}/view：每次调用都 +1，不去重")
    void viewIncrementsEveryTime()
    throws Exception
    {
        User user = createUser("ctrl_view_again");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "反复浏览的信息", user.getId(), 1);

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/view"))
                .andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(post("/api/listings/" + listing.getId() + "/view"))
                .andExpect(jsonPath("$.data").value(2));
        mockMvc.perform(post("/api/listings/" + listing.getId() + "/view"))
                .andExpect(jsonPath("$.data").value(3));

        org.junit.jupiter.api.Assertions.assertEquals(3,
                listingMapper.selectById(listing.getId()).getViewCount());
    }

    @Test
    @DisplayName("POST /api/listings/{id}/view：信息已删除时返回 code=400 且不计数")
    void viewRejectsDeletedListing()
    throws Exception
    {
        User user = createUser("ctrl_view_deleted");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "已删除的信息", user.getId(), 0);

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/view"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        org.junit.jupiter.api.Assertions.assertEquals(0,
                listingMapper.selectById(listing.getId()).getViewCount());
    }

    /* ============ 收藏 ============ */

    @Test
    @DisplayName("POST /api/listings/{id}/favorite：未登录返回 HTTP 401")
    void addFavoriteRequiresLogin()
    throws Exception
    {
        User user = createUser("ctrl_fav_anon");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "要收藏的信息", user.getId(), 1);

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/listings/{id}/favorite：收藏后详情里 favoriteCount=1、favorited=true")
    void addFavoriteUpdatesDetail()
    throws Exception
    {
        User user = createUser("ctrl_fav_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "被收藏的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_fav_user", "password123");

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(get("/api/listings/" + listing.getId()).session(session))
                .andExpect(jsonPath("$.data.favoriteCount").value(1))
                .andExpect(jsonPath("$.data.favorited").value(true));
    }

    @Test
    @DisplayName("POST /api/listings/{id}/favorite：重复收藏是幂等的（收藏数不重复加）")
    void addFavoriteIsIdempotent()
    throws Exception
    {
        User user = createUser("ctrl_fav_idem");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "重复收藏的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_fav_idem", "password123");

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite").session(session))
                .andExpect(jsonPath("$.data").value(true));
        // 第二次返回 false：之前就收藏过了
        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite").session(session))
                .andExpect(jsonPath("$.data").value(false));

        mockMvc.perform(get("/api/listings/" + listing.getId()).session(session))
                .andExpect(jsonPath("$.data.favoriteCount").value(1));

        org.junit.jupiter.api.Assertions.assertEquals(1,
                listingFavoriteMapper.selectCount(new QueryWrapper<>()));
    }

    @Test
    @DisplayName("DELETE /api/listings/{id}/favorite：取消收藏是幂等的")
    void removeFavoriteIsIdempotent()
    throws Exception
    {
        User user = createUser("ctrl_unfav");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "取消收藏的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_unfav", "password123");

        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite").session(session));

        mockMvc.perform(delete("/api/listings/" + listing.getId() + "/favorite").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(true));
        // 本来就没收藏了，再删一次不报错
        mockMvc.perform(delete("/api/listings/" + listing.getId() + "/favorite").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(false));

        mockMvc.perform(get("/api/listings/" + listing.getId()).session(session))
                .andExpect(jsonPath("$.data.favoriteCount").value(0))
                .andExpect(jsonPath("$.data.favorited").value(false));
    }

    @Test
    @DisplayName("GET /api/listings：未登录时 favorited 键整个不出现")
    void listOmitsFavoritedForAnonymous()
    throws Exception
    {
        User user = createUser("ctrl_fav_anon_list");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "游客看到的信息", user.getId(), 1);

        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                // 未登录无从判断"我收藏了哪些" → 键不出现（不是 null，是没有这个键）
                .andExpect(jsonPath("$.data.records[0].favorited").doesNotExist())
                // 浏览量、收藏数是公开信息，始终存在
                .andExpect(jsonPath("$.data.records[0].viewCount").value(0))
                .andExpect(jsonPath("$.data.records[0].favoriteCount").value(0));
    }

    @Test
    @DisplayName("GET /api/listings：已登录未收藏时 favorited=false")
    void listShowsFavoritedFalseForLoggedInUser()
    throws Exception
    {
        User user = createUser("ctrl_fav_false");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "没被收藏的信息", user.getId(), 1);
        MockHttpSession session = loginAs("ctrl_fav_false", "password123");

        mockMvc.perform(get("/api/listings").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].favorited").value(false));
    }

    @Test
    @DisplayName("GET /api/listings：A 收藏了的信息，在 B 那里 favorited 仍是 false")
    void listFavoritedIsScopedToCurrentUser()
    throws Exception
    {
        User owner = createUser("ctrl_fav_owner");
        User other = createUser("ctrl_fav_other");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "被别人收藏的信息", owner.getId(), 1);

        MockHttpSession ownerSession = loginAs("ctrl_fav_owner", "password123");
        mockMvc.perform(post("/api/listings/" + listing.getId() + "/favorite").session(ownerSession));

        MockHttpSession otherSession = loginAs("ctrl_fav_other", "password123");
        mockMvc.perform(get("/api/listings").session(otherSession))
                .andExpect(jsonPath("$.data.records[0].favorited").value(false));

        // 但收藏数是公开的 —— 谁收藏的都算
        mockMvc.perform(get("/api/listings").session(otherSession))
                .andExpect(jsonPath("$.data.records[0].favoriteCount").value(1));
    }

    /* ============ 我的收藏 ============ */

    @Test
    @DisplayName("GET /api/listings/favorites：未登录返回 HTTP 401")
    void myFavoritesRequiresLogin()
    throws Exception
    {
        mockMvc.perform(get("/api/listings/favorites"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/listings/favorites：只返回自己收藏的，total 正确")
    void myFavoritesReturnsOwnFavoritesOnly()
    throws Exception
    {
        User owner = createUser("ctrl_myfav_owner");
        User other = createUser("ctrl_myfav_other");
        Category category = createCategory("装备");
        Listing mine = createListing(1, category.getId(), "我收藏的信息", owner.getId(), 1);
        Listing theirs = createListing(1, category.getId(), "别人收藏的信息", other.getId(), 1);

        MockHttpSession session = loginAs("ctrl_myfav_owner", "password123");
        MockHttpSession otherSession = loginAs("ctrl_myfav_other", "password123");

        // owner 收藏 mine，other 收藏 theirs —— 各自只看到自己的
        mockMvc.perform(post("/api/listings/" + mine.getId() + "/favorite").session(session));
        mockMvc.perform(post("/api/listings/" + theirs.getId() + "/favorite").session(otherSession));

        mockMvc.perform(get("/api/listings/favorites").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(mine.getId()));

        mockMvc.perform(get("/api/listings/favorites").session(otherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(theirs.getId()));
    }

    @Test
    @DisplayName("GET /api/listings/favorites：收藏后被软删除的信息不进列表，total 不虚高")
    void myFavoritesExcludesDeletedListings()
    throws Exception
    {
        User owner = createUser("ctrl_myfav_deleted");
        Category category = createCategory("装备");
        Listing alive = createListing(1, category.getId(), "还活着的收藏", owner.getId(), 1);
        Listing deleted = createListing(1, category.getId(), "被删掉的收藏", owner.getId(), 1);

        MockHttpSession session = loginAs("ctrl_myfav_deleted", "password123");
        // 先收藏（此时信息是正常的），再把其中一条软删除
        mockMvc.perform(post("/api/listings/" + alive.getId() + "/favorite").session(session));
        mockMvc.perform(post("/api/listings/" + deleted.getId() + "/favorite").session(session));

        deleted.setStatus(0);
        listingMapper.updateById(deleted);

        // 收藏记录保留（可追溯），但列表里看不到已删除的，total 也不能虚高
        mockMvc.perform(get("/api/listings/favorites").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(alive.getId()));
    }

    /* ============ 排序 ============ */

    @Test
    @DisplayName("GET /api/listings?sort=hot：浏览量高的排在前面")
    void listSupportsHotSort()
    throws Exception
    {
        User user = createUser("ctrl_sort_user");
        Category category = createCategory("装备");

        // hot 发布时间更早、浏览量更多 —— 只有按热度排它才该在前面，
        // 这样才能证明排序真的生效了（默认按时间排的话 cold 才是第一个）
        Listing hot = createListing(1, category.getId(), "热门信息", user.getId(), 1);
        Listing cold = createListing(1, category.getId(), "冷门信息", user.getId(), 1);
        hot.setCreateTime(LocalDateTime.now().minusDays(1));
        listingMapper.updateById(hot);

        for (int i = 0; i < 5; i++)
        {
            mockMvc.perform(post("/api/listings/" + hot.getId() + "/view"));
        }
        mockMvc.perform(post("/api/listings/" + cold.getId() + "/view"));

        // 默认排序（按时间倒序）：发布时间更晚的 cold 在前
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].id").value(cold.getId()));

        // 热度排序：浏览量更多的 hot 在前
        mockMvc.perform(get("/api/listings").param("sort", "hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].id").value(hot.getId()))
                .andExpect(jsonPath("$.data.records[1].id").value(cold.getId()));
    }

    @Test
    @DisplayName("GET /api/listings：非法 sort 值返回 code=400（排序字段是白名单，不拼进 SQL）")
    void listRejectsInvalidSort()
    throws Exception
    {
        mockMvc.perform(get("/api/listings").param("sort", "id; DROP TABLE listing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }
}
