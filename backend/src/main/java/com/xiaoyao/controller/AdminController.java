package com.xiaoyao.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.CategoryRequest;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.service.CategoryService;
import com.xiaoyao.service.ListingService;
import com.xiaoyao.service.StatisticsService;
import com.xiaoyao.vo.Result;
import com.xiaoyao.vo.StatisticsVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理后台接口
 *
 * 所有端点路径以 /api/admin 开头 —— SecurityConfig 里对整个 /api/admin/** 前缀
 * 强制要求 ROLE_ADMIN 角色。非管理员访问会被过滤器拦下返回 403 JSON，
 * 请求根本进不到本 Controller。
 *
 * 因此本 Controller 不再重复做角色判断，专注业务动作即可。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController
{

    private final ListingService listingService;
    private final CategoryService categoryService;
    private final StatisticsService statisticsService;

    // ============ 信息管理 ============

    /**
     * 分页查询所有信息（含各种状态），支持多维筛选
     * GET /api/admin/listings?type=1&categoryId=2&status=2&userId=3&keyword=xxx&page=1&size=10
     *
     * 与公开 GET /api/listings 的差异：
     *   - 不强制 status=1，管理员能看到隐藏/删除的
     *   - 支持按 userId 反查某用户全部内容
     */
    @GetMapping("/listings")
    public Result<Page<Listing>> listAll(
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size)
    {
        return Result.success(listingService.getAllListings(type, categoryId, status, userId, keyword, page, size));
    }

    /**
     * 隐藏一条信息（status → 2）
     * PUT /api/admin/listings/{id}/hide
     *
     * 为什么用 PUT 而不是 POST？
     *   - PUT 语义是"更新目标资源到指定状态"，隐藏是幂等操作（多次调用结果一致）
     *   - RESTful 风格里"更新状态"用 PUT 更合适
     */
    // @PutMapping：Spring 注解，映射 HTTP PUT 请求
    // 与 @PostMapping 的区别：语义上 PUT 表示"更新"，POST 表示"创建"或"非幂等操作"
    @PutMapping("/listings/{id}/hide")
    public Result<Void> hide(@PathVariable Long id)
    {
        listingService.hideListing(id);
        return Result.success("已隐藏", null);
    }

    /**
     * 物理删除信息（不可恢复）
     * DELETE /api/admin/listings/{id}
     *
     * 注意：与用户端的 DELETE /api/listings/{id} 语义不同——
     *   - 用户端是软删除（status → 0）
     *   - 管理员端是物理删除（DELETE FROM listing）
     * URL 上无法区分，靠 /api 前缀（admin/xxx vs listings/xxx）分开
     */
    @DeleteMapping("/listings/{id}")
    public Result<Void> delete(@PathVariable Long id)
    {
        listingService.physicalDelete(id);
        return Result.success("已删除", null);
    }

    // ============ 分类管理 ============

    /**
     * 查询所有分类（含被禁用的），供后台管理页面展示
     * GET /api/admin/categories
     *
     * 与公开 GET /api/categories 的区别：那个只返回 status=1 的
     */
    @GetMapping("/categories")
    public Result<List<Category>> listAllCategories()
    {
        return Result.success(categoryService.listAll());
    }

    /**
     * 新建分类
     * POST /api/admin/categories
     */
    @PostMapping("/categories")
    public Result<Category> createCategory(@Valid @RequestBody CategoryRequest req)
    {
        return Result.success("创建成功", categoryService.addCategory(req));
    }

    /**
     * 更新分类
     * PUT /api/admin/categories/{id}
     */
    @PutMapping("/categories/{id}")
    public Result<Category> updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody CategoryRequest req)
    {
        return Result.success("更新成功", categoryService.updateCategory(id, req));
    }

    /**
     * 删除分类（软删除，status → 0）
     * DELETE /api/admin/categories/{id}
     *
     * Service 层会先检查是否有活跃 listing 引用；有则抛 IllegalArgumentException，
     * 由 GlobalExceptionHandler 映射为 HTTP 400 + 提示消息
     */
    @DeleteMapping("/categories/{id}")
    public Result<Void> deleteCategory(@PathVariable Long id)
    {
        categoryService.deleteCategory(id);
        return Result.success("已删除", null);
    }

    // ============ 统计 ============

    /**
     * 仪表板统计数据（一次调用返回全部）
     * GET /api/admin/statistics
     */
    @GetMapping("/statistics")
    public Result<StatisticsVO> statistics()
    {
        return Result.success(statisticsService.getStatistics());
    }
}
