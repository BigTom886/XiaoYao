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
 * "信息"（售卖/求购）对象
 * 与后端 Listing 实体保持一致
 */
export interface Listing
{
  id: number
  userId: number
  type: number            // 1-售卖, 2-求购
  categoryId: number
  title: string
  description: string
  price: number | null    // BigDecimal 在 JSON 里是数字
  images: string | null   // 逗号分隔的图片路径
  contact: string
  serverName: string | null
  accountLevel: string | null
  characterName: string | null
  status: number          // 0-已删除, 1-正常, 2-已隐藏
  createTime: string      // ISO 时间字符串
  updateTime: string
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
export function fetchListings(params: ListingQuery = {}): Promise<ApiResult<PageResult<Listing>>>
{
  return request.get<ApiResult<PageResult<Listing>>, ApiResult<PageResult<Listing>>>(
    '/listings',
    { params }
  )
}

/**
 * 查询信息详情
 * @param id 信息 ID，会被拼接到 URL 路径中，对应后端 @PathVariable
 */
export function fetchListingDetail(id: number): Promise<ApiResult<Listing>>
{
  return request.get<ApiResult<Listing>, ApiResult<Listing>>(`/listings/${id}`)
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
 * @returns 后端回填了 id、userId、时间戳 的完整 Listing
 */
export function createListing(payload: CreateListingPayload): Promise<ApiResult<Listing>>
{
  return request.post<ApiResult<Listing>, ApiResult<Listing>>('/listings', payload)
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
 * 分页查询"我发布的信息"
 * 需登录；未登录时后端返回 401
 *
 * 与 fetchListings 的区别：
 *   - 不接受 type/categoryId/keyword 筛选（自己的信息量小，不需要）
 *   - 包含 status=1（正常）和 status=2（已隐藏），排除 status=0（已删除）
 *
 * @param page 页码（从 1 开始）
 * @param size 每页条数
 */
export function fetchMyListings(
  page: number = 1,
  size: number = 10
): Promise<ApiResult<PageResult<Listing>>>
{
  return request.get<ApiResult<PageResult<Listing>>, ApiResult<PageResult<Listing>>>(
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
