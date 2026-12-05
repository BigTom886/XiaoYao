package com.xiaoyao.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.ListingRequest;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.service.ListingService;
import com.xiaoyao.service.RateLimitService;
import com.xiaoyao.service.UserService;
import com.xiaoyao.util.ClientIpResolver;
import com.xiaoyao.vo.ListingDetailVO;
import com.xiaoyao.vo.ListingSummaryVO;
import com.xiaoyao.vo.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

/**
 * 信息（售卖/求购）接口
 *
 * 提供公开浏览：列表分页 + 详情
 */
// @RestController：Spring 注解，等价于 @Controller + @ResponseBody，方法返回值自动序列化为 JSON
@RestController
// @Tag：OpenAPI 文档里的分组名。不加的话 springdoc 用类名当分组，
// Swagger UI 上看到的是 "listing-controller"，看不出这是"信息"相关接口
@Tag(name = "信息", description = "售卖/求购信息的浏览与发布")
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
     * 限流服务
     */
    private final RateLimitService rateLimitService;

    /**
     * 发布频率：同一用户 10 分钟内最多 5 条
     *
     * 这个数不是拍脑袋定的：正常人发一条信息要填标题、描述、传图，两三分钟是常态，
     * 10 分钟 5 条已经接近"认真用户"的上限了。
     * 而灌水脚本一秒能发几十条 —— 这条限制对正常用户无感，对脚本是硬墙。
     */
    private static final int CREATE_LIMIT = 5;
    private static final Duration CREATE_WINDOW = Duration.ofMinutes(10);

    /**
     * 上传频率：同一用户 10 分钟内最多 30 次上传请求
     *
     * 比发布宽松得多：一次发布最多传 5 张图，但用户可能反复删了重传。
     * 这个限制主要是挡住"把上传接口当图床刷"的行为。
     */
    private static final int UPLOAD_LIMIT = 30;
    private static final Duration UPLOAD_WINDOW = Duration.ofMinutes(10);

    /**
     * 浏览量计数频率：同一客户端 IP 1 分钟内最多 60 次
     *
     * 正常浏览速度大约 20 次/分钟（每条信息停留 3 秒），60 次有 3 倍余量，
     * 用户无感。但一段 curl 循环就能把一条信息刷到十万 ——
     * 浏览量是"热度排序"的输入，被刷了排序就废了。
     *
     * 按 IP 而不是按用户：这个接口对游客开放，游客没有账号可按。
     */
    private static final int VIEW_LIMIT = 60;
    private static final Duration VIEW_WINDOW = Duration.ofMinutes(1);

    /**
     * 分页查询公开信息
     * 访问示例:
     *   GET /api/listings
     *   GET /api/listings?type=1&categoryId=2&keyword=宝石&page=1&size=10
     *   GET /api/listings?sort=hot
     *
     * 返回 ListingSummaryVO 而不是原始 Entity：
     *   - 每条都带上了 categoryName / userNickname（Service 层批量补齐）
     *   - images 已解析成数组
     *   - 不返回联系方式（公开列表看不到 contact，详情页才展示）
     */
    // @GetMapping：映射 HTTP GET 请求
    @GetMapping
    public Result<Page<ListingSummaryVO>> list(
            // @RequestParam：Spring 注解，从 URL 查询参数中取值
            // required = false 表示该参数可选（默认 true 时缺失会报错）
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            // 排序方式：latest（默认，按时间倒序）/ hot（按浏览量倒序）
            // 非法值由 Service 层的枚举白名单挡住 → 400
            @RequestParam(required = false) String sort,
            // defaultValue：参数缺失时使用的默认值（页码默认 1，每页默认 10 条）
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            // Authentication 可能为 null（游客访问公开接口时），由 Service 统一处理
            Authentication authentication)
    {
        Long currentUserId = userService.resolveCurrentUserId(authentication);
        return Result.success(
                listingService.pageListings(type, categoryId, keyword, currentUserId, sort, page, size));
    }

    /**
     * 查询信息详情
     * 访问: GET /api/listings/{id}
     *
     * 返回 ListingDetailVO（不是原始 Entity）：包含分类名、发布者昵称，
     * 且 images 已由逗号分隔的存储格式解析成数组，前端可直接遍历展示。
     */
    @GetMapping("/{id}")
    public Result<ListingDetailVO> detail(
            // @PathVariable：Spring 注解，从 URL 路径中取值，与 @GetMapping("/{id}") 里的占位符对应
            @PathVariable Long id,
            Authentication authentication)
    {
        Long currentUserId = userService.resolveCurrentUserId(authentication);
        ListingDetailVO detail = listingService.getDetailById(id, currentUserId);
        if (detail == null)
        {
            return Result.error(404, "信息不存在或已被删除");
        }
        return Result.success(detail);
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
    public Result<ListingSummaryVO> create(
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

        // 发布限流：按用户计，放在入库之前
        rateLimitService.acquireOrThrow(
                "listing:create:" + user.getId(),
                CREATE_LIMIT,
                CREATE_WINDOW,
                "发布过于频繁，请稍后再试");

        Listing created = listingService.createListing(req, user.getId());
        // 转成 Summary VO：和列表接口的字段结构保持一致，前端不用写两套解析
        return Result.success("发布成功", listingService.toSummary(created, user.getId()));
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

        rateLimitService.acquireOrThrow(
                "listing:upload:" + user.getId(),
                UPLOAD_LIMIT,
                UPLOAD_WINDOW,
                "上传过于频繁，请稍后再试");

        List<String> urls = listingService.attachImages(id, user.getId(), files);
        return Result.success("上传成功", urls);
    }

    /**
     * 编辑自己发布的信息
     * 访问: PUT /api/listings/{id}，需登录
     *
     * 权限模型与删除一致：
     *   - 未登录 → SecurityConfig 拦截，401
     *   - 已登录但非作者 → Service 抛 SecurityException → GlobalExceptionHandler 转 403
     *   - 已登录且是作者 → 成功
     *
     * 用 PUT 而不是 PATCH：前端提交的是完整表单（所有可编辑字段都会带上），
     * 语义上就是"用这份内容整体替换"，PUT 的幂等语义正好对上。
     */
    // @PutMapping：Spring 注解，映射 HTTP PUT 请求
    @PutMapping("/{id}")
    public Result<ListingSummaryVO> update(
            @PathVariable Long id,
            @Valid @RequestBody ListingRequest req,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        Listing updated = listingService.updateMyListing(id, user.getId(), req);
        // 和发布接口保持一致：返回 Summary VO，前端拿到的字段结构和列表里的一样
        return Result.success("保存成功", listingService.toSummary(updated, user.getId()));
    }

    /**
     * 分页查询"我发布的信息"
     * 访问: GET /api/listings/my?page=1&size=10，需登录
     *
     * 与公开的 GET /api/listings 不同：
     *   - 不接受 type/categoryId/keyword 筛选（自己的信息量小，不需要）
     *   - 包含 status=1（正常）、status=2（已隐藏）和 status=3（已售出），排除 status=0（已删除）
     *
     * 路由顺序敏感：这条必须在 GET /{id} 之前，
     * 否则 Spring 会把 "my" 当成 {id} 去匹配，
     * 然后走 Long id 参数转换失败 → 400
     * 但因为方法是按 @GetMapping 里的路径精确匹配（"my" 是字面量、"{id}" 是模板），
     * Spring 优先精确匹配，所以物理位置其实不影响，这里保留惯例排序即可
     */
    @GetMapping("/my")
    public Result<Page<ListingSummaryVO>> myListings(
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

    // ================== 已售出 / 重新上架 ==================

    /**
     * 把自己的信息标记为已售出
     * 访问: PUT /api/listings/{id}/sold，需登录
     *
     * 语义：
     *   - 标记后 status 变为 3，信息从公开列表消失，但详情页仍可通过链接访问
     *   - 只有作者本人能操作（非作者 → 403）
     *   - 对"求购"类信息，前端会显示为"已成交"，后端统一记作已售出
     *   - 幂等：重复调用不会报错，也不会刷新售出时间
     */
    // @PutMapping：Spring 注解，映射 HTTP PUT 请求。
    // 用它而不是 POST，是因为"把状态改成已售出"是幂等操作：调用 N 次结果一致
    @PutMapping("/{id}/sold")
    public Result<ListingSummaryVO> markSold(
            @PathVariable Long id,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        Listing updated = listingService.markSold(id, user.getId());
        String label = updated.getType() != null && updated.getType() == 2 ? "已成交" : "已售出";
        return Result.success("已标记为" + label, listingService.toSummary(updated, user.getId()));
    }

    /**
     * 把已售出的信息重新上架
     * 访问: DELETE /api/listings/{id}/sold，需登录
     *
     * 为什么用 DELETE：它撤销的是"已售出"这个标记，语义上是删除该状态。
     * 幂等：本来就在售时重复调用不报错。
     */
    @DeleteMapping("/{id}/sold")
    public Result<ListingSummaryVO> unmarkSold(
            @PathVariable Long id,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        Listing updated = listingService.unmarkSold(id, user.getId());
        return Result.success("已重新上架", listingService.toSummary(updated, user.getId()));
    }

    // ================== 浏览量 ==================

    /**
     * 记录一次浏览
     * 访问: POST /api/listings/{id}/view
     *
     * ⚠️ 这个接口是**公开**的（游客浏览也要计数），
     *    所以 SecurityConfig 里必须显式放行 POST：
     *    只有 GET /api/listings/** 是 permitAll，POST 会落到 anyRequest().authenticated()
     *    → 游客打开详情页直接 401，整个浏览功能就废了。
     *
     * 为什么不把计数挂在 GET /api/listings/{id} 上：
     *   - 编辑页加载表单也要 GET 详情，作者每次编辑都给自己刷一次浏览量
     *   - 详情页有"重新加载"按钮，失败重试会重复计数
     *   - GET 带副作用就不再幂等，代理缓存和爬虫预取都会放大计数
     *
     * 口径：每次打开详情页 +1。不做 session 去重、不排除作者、刷新页面再计一次。
     */
    @PostMapping("/{id}/view")
    public Result<Integer> recordView(
            @PathVariable Long id,
            HttpServletRequest request)
    {
        // 限流：这是个写接口，不限流的话一段脚本就能把热度刷废
        rateLimitService.acquireOrThrow(
                "listing:view:" + ClientIpResolver.clientIp(request),
                VIEW_LIMIT,
                VIEW_WINDOW,
                "操作过于频繁，请稍后再试");

        // 信息不存在或已下架 → IllegalArgumentException → GlobalExceptionHandler 转 400
        return Result.success(listingService.recordView(id));
    }

    // ================== 收藏 ==================

    /**
     * 收藏一条信息（需登录）
     * 访问: POST /api/listings/{id}/favorite
     *
     * 幂等：已经收藏过再点一次，不会报错、收藏数也不会重复加。
     */
    @PostMapping("/{id}/favorite")
    public Result<Boolean> addFavorite(
            @PathVariable Long id,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }
        // true = 本次新增；false = 之前就收藏过
        return Result.success(listingService.addFavorite(id, user.getId()));
    }

    /**
     * 取消收藏（需登录）
     * 访问: DELETE /api/listings/{id}/favorite
     *
     * 幂等：本来就没收藏时再点一次，不报错。
     */
    @DeleteMapping("/{id}/favorite")
    public Result<Boolean> removeFavorite(
            @PathVariable Long id,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }
        // true = 本次真的删掉了；false = 本来就没收藏
        return Result.success(listingService.removeFavorite(id, user.getId()));
    }

    /**
     * 分页查询"我的收藏"（需登录）
     * 访问: GET /api/listings/favorites?page=1&size=12
     *
     * ⚠️ SecurityConfig 里必须把这条规则放在 GET /api/listings/** 的 permitAll **之前**，
     *    否则它会被 permitAll 先命中，游客就能拿到别人的收藏列表。
     *
     * 只返回还能看到的信息：被软删除或被管理员隐藏的不在列表里，
     * 但收藏记录保留（可追溯、可恢复）。
     */
    @GetMapping("/favorites")
    public Result<Page<ListingSummaryVO>> myFavorites(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int size,
            Authentication authentication)
    {
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }
        return Result.success(listingService.getMyFavorites(user.getId(), page, size));
    }
}
