package com.xiaoyao.controller;

import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户公开主页接口测试
 *
 * 除了验证功能，还有一半是在验证**隐私边界**：
 * 主页是公开的，任何人不登录都能看，所以"不能出现什么字段"和"能出现什么"同样重要。
 */
class UserControllerTest extends IntegrationTestBase
{

    @Test
    @DisplayName("GET /api/users/{id}：返回昵称、注册时间、公开信息数与最近信息")
    void profileReturnsPublicInfo()
    throws Exception
    {
        User user = createUser("profile_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "我的第一条", user.getId(), 1);
        createListing(2, category.getId(), "我的第二条", user.getId(), 1);

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(user.getId()))
                .andExpect(jsonPath("$.data.nickname").value("profile_user的昵称"))
                .andExpect(jsonPath("$.data.listingCount").value(2))
                .andExpect(jsonPath("$.data.recentListings").isArray())
                .andExpect(jsonPath("$.data.recentListings.length()").value(2))
                .andExpect(jsonPath("$.data.createTime").exists());
    }

    @Test
    @DisplayName("GET /api/users/{id}：不泄露用户名、联系方式和内部字段")
    void profileDoesNotLeakPrivateFields()
    throws Exception
    {
        User user = createUser("secret_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "公开信息", user.getId(), 1);

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isOk())
                // username 是登录名，公开出去等于给撞库递梯子
                .andExpect(jsonPath("$.data.username").doesNotExist())
                // 联系方式只在详情页按条展示，不该在主页一次性铺开
                .andExpect(jsonPath("$.data.contact").doesNotExist())
                .andExpect(jsonPath("$.data.status").doesNotExist())
                .andExpect(jsonPath("$.data.role").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/users/{id}：最近信息里不含联系方式")
    void recentListingsOmitContact()
    throws Exception
    {
        User user = createUser("profile_contact_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "有联系方式的信息", user.getId(), 1);

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recentListings[0].contact").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/users/{id}：只统计公开信息，排除已隐藏和已删除")
    void profileCountsOnlyVisibleListings()
    throws Exception
    {
        User user = createUser("profile_mixed_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "正常", user.getId(), 1);
        createListing(1, category.getId(), "已隐藏", user.getId(), 2);
        createListing(1, category.getId(), "已删除", user.getId(), 0);

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.listingCount").value(1))
                .andExpect(jsonPath("$.data.recentListings.length()").value(1))
                .andExpect(jsonPath("$.data.recentListings[0].title").value("正常"));
    }

    @Test
    @DisplayName("GET /api/users/{id}：用户不存在返回 code=404")
    void profileReturns404ForMissingUser()
    throws Exception
    {
        mockMvc.perform(get("/api/users/999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @DisplayName("GET /api/users/{id}：被禁用账号对外表现为不存在")
    void profileHidesDisabledUser()
    throws Exception
    {
        User user = createUser("disabled_profile");
        user.setStatus(0);
        userMapper.updateById(user);

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @DisplayName("GET /api/users/{id}/listings：分页返回该用户的公开信息")
    void listingsArePaginated()
    throws Exception
    {
        User user = createUser("profile_page_user");
        User other = createUser("profile_other_user");
        Category category = createCategory("装备");

        for (int i = 0; i < 3; i++)
        {
            createListing(1, category.getId(), "我的第 " + i + " 条", user.getId(), 1);
        }
        createListing(1, category.getId(), "别人的", other.getId(), 1);

        mockMvc.perform(get("/api/users/" + user.getId() + "/listings?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[0].userId").value(user.getId()));
    }

    @Test
    @DisplayName("GET /api/users/{id}/listings：只返回正常状态的信息")
    void listingsExcludeHidden()
    throws Exception
    {
        User user = createUser("profile_hidden_user");
        Category category = createCategory("装备");
        Listing visible = createListing(1, category.getId(), "可见", user.getId(), 1);
        createListing(1, category.getId(), "被隐藏", user.getId(), 2);

        mockMvc.perform(get("/api/users/" + user.getId() + "/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(visible.getId()));
    }

    @Test
    @DisplayName("GET /api/users/{id}/listings：用户不存在返回 code=404")
    void listingsReturn404ForMissingUser()
    throws Exception
    {
        mockMvc.perform(get("/api/users/999999/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404));
    }
}
