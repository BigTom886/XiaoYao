package com.xiaoyao.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.ListingRequest;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.service.ListingService;
import com.xiaoyao.service.UserService;
import com.xiaoyao.vo.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 信息（售卖/求购）接口
 *
 * 提供公开浏览：列表分页 + 详情
 */
// @RestController：Spring 注解，等价于 @Controller + @ResponseBody，方法返回值自动序列化为 JSON
@RestController
// @RequestMapping：指定该控制器所有接口的公共 URL 前缀
@RequestMapping("/api/listings")
// @RequiredArgsConstructor：Lombok 注解，为 final 字段生成构造函数用于依赖注入
@RequiredArgsConstructor
public class ListingController
{

    private final ListingService listingService;

    /**
     * 需要 UserService 是因为：Authentication.getName() 拿到的是用户名（登录时塞的 principal），
     * 而 Listing 表里存的是 user_id，两者之间需要一次翻译
     */
    private final UserService userService;

    /**
     * 分页查询公开信息
     * 访问示例:
     *   GET /api/listings
     *   GET /api/listings?type=1&categoryId=2&keyword=宝石&page=1&size=10
     */
    // @GetMapping：映射 HTTP GET 请求
    @GetMapping
    public Result<Page<Listing>> list(
            // @RequestParam：Spring 注解，从 URL 查询参数中取值
            // required = false 表示该参数可选（默认 true 时缺失会报错）
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            // defaultValue：参数缺失时使用的默认值（页码默认 1，每页默认 10 条）
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size)
    {
        return Result.success(listingService.pageListings(type, categoryId, keyword, page, size));
    }

    /**
     * 查询信息详情
     * 访问: GET /api/listings/{id}
     */
    @GetMapping("/{id}")
    public Result<Listing> detail(
            // @PathVariable：Spring 注解，从 URL 路径中取值，与 @GetMapping("/{id}") 里的占位符对应
            @PathVariable Long id)
    {
        Listing listing = listingService.getById(id);
        if (listing == null)
        {
            return Result.error(404, "信息不存在或已被删除");
        }
        return Result.success(listing);
    }

    /**
     * 发布信息（售卖 or 求购）
     * 访问: POST /api/listings，需登录
     *
     * SecurityConfig 里的规则：
     *   .requestMatchers(HttpMethod.GET, "/api/listings", "/api/listings/**").permitAll()
     *   .anyRequest().authenticated()
     * → 只有 GET 是公开的，POST/PUT/DELETE 都需要认证；未登录时被 EntryPoint 拦下并返回 401
     */
    @PostMapping
    public Result<Listing> create(
            // @Valid：触发 ListingRequest 上的字段校验（@NotNull、@Size、@Pattern 等）
            // @RequestBody：把 HTTP 请求体的 JSON 反序列化为 Java 对象
            @Valid @RequestBody ListingRequest req,
            // Authentication：Spring Security 自动注入当前登录用户的认证信息
            //   - 未登录不会走到这里（过滤器已拦截，返回 401）
            //   - authentication.getName() 是登录时塞进去的用户名
            Authentication authentication)
    {
        // 用户名 → User 实体 → id
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            // 极端情况：Session 里有用户名但数据库里已被删除
            return Result.error(401, "用户不存在或已被删除");
        }

        Listing created = listingService.createListing(req, user.getId());
        return Result.success("发布成功", created);
    }

    /**
     * 上传信息图片（多文件）
     * 访问: POST /api/listings/{id}/images
     *   - 需登录
     *   - 只允许 Listing 的作者本人上传
     *   - 单条 Listing 累计最多 5 张
     *   - 单张 ≤5MB，仅 JPEG/PNG/WEBP
     *
     * 与前端约定：请求 Content-Type 为 multipart/form-data，字段名固定为 "files"
     * 例如前端 FormData:
     *   const fd = new FormData();
     *   files.forEach(f => fd.append('files', f));
     *
     * 返回：更新后的完整图片 URL 列表（含已有 + 新增）
     */
    @PostMapping("/{id}/images")
    public Result<List<String>> uploadImages(
            @PathVariable Long id,
            // @RequestPart：Spring 注解，从 multipart/form-data 请求中取出指定字段
            // 与 @RequestParam 类似，但更适合文件上传场景（能正确处理二进制流）
            @RequestPart("files") MultipartFile[] files,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        List<String> urls = listingService.attachImages(id, user.getId(), files);
        return Result.success("上传成功", urls);
    }

    /**
     * 分页查询"我发布的信息"
     * 访问: GET /api/listings/my?page=1&size=10，需登录
     *
     * 与公开的 GET /api/listings 不同：
     *   - 不接受 type/categoryId/keyword 筛选（自己的信息量小，不需要）
     *   - 包含 status=1（正常）和 status=2（已隐藏），排除 status=0（已删除）
     *
     * 路由顺序敏感：这条必须在 GET /{id} 之前，
     * 否则 Spring 会把 "my" 当成 {id} 去匹配，
     * 然后走 Long id 参数转换失败 → 400
     * 但因为方法是按 @GetMapping 里的路径精确匹配（"my" 是字面量、"{id}" 是模板），
     * Spring 优先精确匹配，所以物理位置其实不影响，这里保留惯例排序即可
     */
    @GetMapping("/my")
    public Result<Page<Listing>> myListings(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }
        return Result.success(listingService.getMyListings(user.getId(), page, size));
    }

    /**
     * 删除自己发布的信息（软删除，行仍在库里）
     * 访问: DELETE /api/listings/{id}，需登录
     *
     * 权限模型：
     *   - 未登录 → SecurityConfig 拦截，401
     *   - 已登录但非作者 → Service 抛 SecurityException → GlobalExceptionHandler 转 403
     *   - 已登录且是作者 → 成功
     */
    // @DeleteMapping：Spring 注解，映射 HTTP DELETE 请求
    // 语义上表示"删除资源"，RESTful 风格中比 POST /delete 更规范
    @DeleteMapping("/{id}")
    public Result<Void> delete(
            @PathVariable Long id,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        // Service 内部做所有权校验，越权时抛 SecurityException 由全局处理器接住
        listingService.deleteMyListing(id, user.getId());
        return Result.success("删除成功", null);
    }
}
