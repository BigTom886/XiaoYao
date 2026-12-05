// 引入我们封装好的 axios 实例（自带 /api 前缀、Session Cookie、统一错误处理）
import request from '@/utils/request'

/**
 * TypeScript interface：定义"分类"对象的字段和类型
 * 字段名对应后端 Category 实体（MyBatis-Plus 会把 snake_case 列名映射为 camelCase）
 */
export interface Category
{
  id: number
  name: string
  icon: string | null
  sortOrder: number
  status: number
}

/**
 * 信息列表项对象（对应后端 ListingSummaryVO）
 *
 * 公开列表、我的发布、管理后台列表三处共用这一个类型。
 *
 * 与后端 listing 表的差异：
 *   - images 是数组：后端把存储用的逗号分隔字符串解析好了，前端可直接遍历
 *   - 多出 categoryName / userNickname：后端批量关联查出来的，前端不用再反查
 *   - contact 是可选的：公开列表不返回联系方式（只有"我的发布"和管理后台才有）
 */
export interface ListingSummary
{
  id: number
  userId: number
  type: number            // 1-售卖, 2-求购
  categoryId: number
  categoryName: string    // 分类名，取不到时后端给"未分类"
  title: string
  description: string
  price: number | null    // BigDecimal 在 JSON 里是数字；null 表示面议
  images: string[]        // 图片 URL 数组，没有图片时为空数组
  contact?: string | null // 公开列表里没有这个字段
  serverName: string | null
  accountLevel: number | null
  characterName: string | null
  status: number          // 0-已删除, 1-正常, 2-已隐藏, 3-已售出
  soldTime: string | null // 售出时间；null 表示仍在售
  userNickname: string    // 发布者昵称，取不到时后端给"匿名玩家"
  createTime: string      // ISO 时间字符串
  updateTime: string
  viewCount: number       // 浏览量：每次打开详情页 +1
  favoriteCount: number   // 收藏数：这条信息被收藏的总次数（所有人都算）
  /**
   * 当前登录用户是否已收藏
   *
   * 三态语义（后端用 @JsonInclude(NON_NULL) 区分）：
   *   undefined → 键不出现 → 未登录，无从判断
   *   false     → 已登录，但没收藏
   *   true      → 已收藏
   *
   * ⚠️ 判断必须写 === true，不能写真值判断 ——
   *   undefined 和 false 在真值判断下都是"假"，分不清就没法决定要不要跳登录页。
   */
  favorited?: boolean
}

/**
 * 信息详情对象（对应后端 ListingDetailVO）
 *
 * 在列表项的基础上多了发布者注册时间；联系方式详情页一定会返回。
 */
export interface ListingDetail extends ListingSummary
{
  contact: string | null          // 已售出时后端不下发（null），详情页显示"联系方式已隐藏"
  userCreateTime: string | null   // 发布者注册时间
}

/**
 * 分页结果：与 MyBatis-Plus 的 Page<T> 结构对应
 * 泛型 <T>：让这个接口可以复用，比如 PageResult<Listing>、PageResult<User> 等
 */
export interface PageResult<T>
{
  records: T[]      // 当前页的数据列表
  total: number     // 总记录数
  size: number      // 每页大小
  current: number   // 当前页码
  pages: number     // 总页数
}

/**
 * 后端统一响应结构，与 backend/vo/Result.java 对应
 * 由于响应拦截器已经检查过 code === 200，业务代码通常只关心 data 字段
 */
export interface ApiResult<T>
{
  code: number
  message: string
  data: T
}

/**
 * 列表排序方式
 *
 * latest：按发布时间倒序（默认）
 * hot   ：按浏览量倒序（并列时按 id 倒序，保证分页稳定）
 *
 * 后端用白名单枚举解析这个值，非法值会返回 code=400，绝不会拼进 SQL。
 */
export type ListingSort = 'latest' | 'hot'

/**
 * 查询信息列表的参数对象
 * 字段全部可选，? 表示这个字段可以不传
 */
export interface ListingQuery
{
  type?: number
  categoryId?: number
  keyword?: string
  page?: number
  size?: number
  sort?: ListingSort
}

/**
 * 获取所有启用中的分类
 * 返回类型 Promise<ApiResult<Category[]>>：异步函数最终 resolve 出一个 ApiResult 对象
 */
export function fetchCategories(): Promise<ApiResult<Category[]>>
{
  // request.get 返回的已经是拦截器解包过的 Result 对象
  // 使用泛型 <ApiResult<Category[]>> 告诉 TS 返回值的具体类型
  return request.get<ApiResult<Category[]>, ApiResult<Category[]>>('/categories')
}

/**
 * 分页查询公开信息
 * params 参数：查询条件对象，浏览器会自动拼接成 ?type=1&categoryId=2&... 形式
 */
export function fetchListings(params: ListingQuery = {}): Promise<ApiResult<PageResult<ListingSummary>>>
{
  return request.get<ApiResult<PageResult<ListingSummary>>, ApiResult<PageResult<ListingSummary>>>(
    '/listings',
    { params }
  )
}

/**
 * 查询信息详情
 * @param id 信息 ID，会被拼接到 URL 路径中，对应后端 @PathVariable
 *
 * 返回的 ListingDetail 已经带上了分类名、发布者昵称，
 * 且 images 是解析好的数组（后端已完成拆分），前端无需再处理字符串。
 */
export function fetchListingDetail(id: number): Promise<ApiResult<ListingDetail>>
{
  return request.get<ApiResult<ListingDetail>, ApiResult<ListingDetail>>(`/listings/${id}`)
}

/**
 * 创建信息（售卖或求购）时提交给后端的载荷
 * 字段与后端 ListingRequest DTO 保持一致
 *
 * 注意：
 *   - userId 不在这里 —— 后端从 Session 里拿，防止越权发布
 *   - status / createTime / updateTime 全由服务端管理
 *   - images 逗号分隔字符串；发布时通常留空，图片走单独的 uploadImages 接口后回填
 */
export interface CreateListingPayload
{
  type: number              // 1-售卖, 2-求购
  categoryId: number
  title: string
  description: string
  price?: number | null     // 面议时传 null 或不传
  images?: string | null    // 一般发布时留空
  contact: string
  serverName?: string | null
  accountLevel?: number | null
  characterName?: string | null
}

/**
 * 发布信息（售卖 / 求购）
 * 需登录；未登录时后端返回 401，request 拦截器会弹提示并跳登录页
 *
 * @param payload 表单数据
 * @returns 后端回填了 id、userId、时间戳 的完整信息
 */
export function createListing(payload: CreateListingPayload): Promise<ApiResult<ListingSummary>>
{
  return request.post<ApiResult<ListingSummary>, ApiResult<ListingSummary>>('/listings', payload)
}

/**
 * 上传图片到指定 Listing
 * 需登录 & 必须是该 Listing 的作者本人
 *
 * 后端约定：
 *   - Content-Type: multipart/form-data
 *   - 字段名固定为 "files"（与 @RequestPart("files") 对应）
 *   - 单条 Listing 累计最多 5 张，单张 ≤5MB，仅支持 JPEG/PNG/WEBP
 *
 * @param listingId 目标 Listing 的 ID
 * @param files     File[] 或 FileList —— 浏览器 <input type="file"> 的原生对象
 * @returns 更新后的完整图片 URL 列表（含已有 + 新增）
 */
export function uploadImages(
  listingId: number,
  files: File[] | FileList
): Promise<ApiResult<string[]>>
{
  // FormData：浏览器内置 API，专门用于构造 multipart/form-data 请求体
  const fd = new FormData()
  // FileList 不是数组但可迭代；用 Array.from 统一转成数组便于 forEach
  Array.from(files).forEach(f => fd.append('files', f))

  // axios 会根据 FormData 自动设置 Content-Type: multipart/form-data; boundary=...
  // 我们不需要手动写 headers（手动写反而会漏掉 boundary 导致后端解析失败）
  return request.post<ApiResult<string[]>, ApiResult<string[]>>(
    `/listings/${listingId}/images`,
    fd
  )
}

/**
 * 编辑信息（整体替换可编辑字段）
 * 需登录 & 必须是该 Listing 的作者本人
 *
 * 与 createListing 用的是同一个 DTO，区别在于 images 的语义：
 *   - 不传（undefined/null）：保留原有图片不动
 *   - 传字符串：整体替换（编辑页用它来"删除某张图"）
 *   - 传空串：清空所有图片
 *
 * 编辑页的提交流程是"先 PUT 保存保留的图片，再调 uploadImages 追加新选的图片"，
 * 因为上传接口只做追加、不做替换。
 *
 * 后端可能返回的错误：
 *   - 401：未登录
 *   - 403：不是作者
 *   - 400：信息不存在 / 已删除或已隐藏 / 分类无效 / 字段校验失败
 */
export function updateListing(
  id: number,
  payload: CreateListingPayload
): Promise<ApiResult<ListingSummary>>
{
  return request.put<ApiResult<ListingSummary>, ApiResult<ListingSummary>>(`/listings/${id}`, payload)
}

/**
 * 把信息标记为已售出
 *
 * 需登录 & 必须是该 Listing 的作者本人。
 * 标记后信息从公开列表消失，但详情页仍可通过链接访问（显示"已售出"）。
 * 幂等：重复调用不会报错，也不会刷新售出时间。
 *
 * @returns 更新后的信息（status=3，soldTime 为售出时间）
 */
export function markListingSold(id: number): Promise<ApiResult<ListingSummary>>
{
  return request.put<ApiResult<ListingSummary>, ApiResult<ListingSummary>>(`/listings/${id}/sold`)
}

/**
 * 把已售出的信息重新上架
 *
 * 需登录 & 必须是该 Listing 的作者本人。
 * 幂等：本来就在售时重复调用不会报错。
 *
 * @returns 更新后的信息（status=1，soldTime=null）
 */
export function unmarkListingSold(id: number): Promise<ApiResult<ListingSummary>>
{
  return request.delete<ApiResult<ListingSummary>, ApiResult<ListingSummary>>(`/listings/${id}/sold`)
}

/**
 * 分页查询"我发布的信息"
 * 需登录；未登录时后端返回 401
 *
 * 与 fetchListings 的区别：
 *   - 不接受 type/categoryId/keyword 筛选（自己的信息量小，不需要）
 *   - 包含 status=1（正常）、status=2（已隐藏）和 status=3（已售出），排除 status=0（已删除）
 *
 * @param page 页码（从 1 开始）
 * @param size 每页条数
 */
export function fetchMyListings(
  page: number = 1,
  size: number = 10
): Promise<ApiResult<PageResult<ListingSummary>>>
{
  return request.get<ApiResult<PageResult<ListingSummary>>, ApiResult<PageResult<ListingSummary>>>(
    '/listings/my',
    { params: { page, size } }
  )
}

/**
 * 删除自己发布的信息（软删除，行仍在库里）
 * 需登录 & 必须是该 Listing 的作者本人
 *
 * 后端可能返回的错误：
 *   - 401：未登录
 *   - 403：不是作者，SecurityException
 *   - 400：信息不存在
 *
 * 返回值 data 是 null；调用方只关心是否 resolve（成功）或 reject（失败）
 */
export function deleteListing(id: number): Promise<ApiResult<null>>
{
  return request.delete<ApiResult<null>, ApiResult<null>>(`/listings/${id}`)
}

/**
 * 记录一次浏览（浏览量 +1）
 *
 * 为什么不是把计数塞进 fetchListingDetail：
 *   GET 一旦有了副作用就不再幂等。详情页有"重新加载"按钮，编辑页也要 GET 同一条信息，
 *   挂在 GET 上会让刷新、编辑、甚至爬虫预取全都刷计数。
 *   独立成 POST 之后，"打开一次详情页 = 记一次"这条规则才成立。
 *
 * 公开可访问（游客浏览也计数），但按客户端 IP 限流（60 次/分钟）。
 *
 * silent: true —— 计数失败不该给用户弹红色报错，它只是个后台统计。
 *
 * @param id 信息 ID
 * @returns 自增后的最新浏览量
 */
export function recordListingView(id: number): Promise<ApiResult<number>>
{
  return request.post<ApiResult<number>, ApiResult<number>>(
    `/listings/${id}/view`,
    null,
    { silent: true }
  )
}

/**
 * 收藏一条信息
 * 需登录；未登录时后端返回 401
 *
 * 幂等：重复收藏不会报错，返回的 data 是 false（表示"之前就收藏过"）。
 * data 为 true 表示本次真的新增了一条收藏记录。
 */
export function addFavorite(id: number): Promise<ApiResult<boolean>>
{
  return request.post<ApiResult<boolean>, ApiResult<boolean>>(`/listings/${id}/favorite`)
}

/**
 * 取消收藏
 * 需登录；未登录时后端返回 401
 *
 * 幂等：本来就没收藏也不报错，返回的 data 是 false。
 */
export function removeFavorite(id: number): Promise<ApiResult<boolean>>
{
  return request.delete<ApiResult<boolean>, ApiResult<boolean>>(`/listings/${id}/favorite`)
}

/**
 * 分页查询"我收藏的信息"
 * 需登录；未登录时后端返回 401（后端已在 SecurityConfig 里把这条规则放在 permitAll 之前）
 *
 * 后端只返回"还能看到"的信息 —— 已被软删除的信息会从列表里过滤掉，
 * 但收藏记录本身保留（可追溯、可恢复）。
 */
export function fetchFavorites(
  page: number = 1,
  size: number = 12
): Promise<ApiResult<PageResult<ListingSummary>>>
{
  return request.get<ApiResult<PageResult<ListingSummary>>, ApiResult<PageResult<ListingSummary>>>(
    '/listings/favorites',
    { params: { page, size } }
  )
}
