// 管理后台专用 API 层
// 所有函数最终请求路径都以 /api/admin 开头，SecurityConfig 强制要求 ROLE_ADMIN
// 非管理员调用会被后端拦下（403），拦截器会弹提示

import request from '@/utils/request'
import type {
  ApiResult,
  Category,
  Listing,
  PageResult
} from '@/api/listing'

/**
 * 管理员查询信息列表的筛选参数
 *
 * 与公开的 ListingQuery 不同：
 *   - 增加 status（0/1/2）—— 用户端只看 status=1，管理员什么都能看
 *   - 增加 userId —— 用来"查某个用户的所有历史发布"
 */
export interface AdminListingQuery
{
  type?: number
  categoryId?: number
  status?: number
  userId?: number
  keyword?: string
  page?: number
  size?: number
}

/**
 * 分类新建/更新时的载荷
 * 字段与后端 CategoryRequest DTO 保持一致
 */
export interface CategoryPayload
{
  name: string
  icon?: string | null
  sortOrder?: number | null
}

/**
 * 单个分类的统计条目（用于饼图/柱状图）
 */
export interface CategoryStat
{
  categoryId: number
  categoryName: string
  count: number
}

/**
 * 每日发布数（用于折线图）
 * date 是 ISO 日期字符串（yyyy-MM-dd），可直接给 ECharts / Chart.js 当 X 轴
 */
export interface DailyStat
{
  date: string
  count: number
}

/**
 * 仪表板统计数据（一次调用返回全部）
 * 与后端 StatisticsVO 保持一致
 */
export interface Statistics
{
  totalListings: number
  totalUsers: number
  recentListingCount: number
  categoryStats: CategoryStat[]
  dailyStats: DailyStat[]
}

// ============ 信息管理 ============

/**
 * 管理员：分页查询所有信息（含各种状态）
 * GET /api/admin/listings
 */
export function fetchAllListings(
  params: AdminListingQuery = {}
): Promise<ApiResult<PageResult<Listing>>>
{
  return request.get<ApiResult<PageResult<Listing>>, ApiResult<PageResult<Listing>>>(
    '/admin/listings',
    { params }
  )
}

/**
 * 管理员：隐藏一条信息（status → 2）
 * PUT /api/admin/listings/{id}/hide
 *
 * 幂等：已隐藏的重复调用也返回成功，不会报错
 */
export function hideListing(id: number): Promise<ApiResult<null>>
{
  return request.put<ApiResult<null>, ApiResult<null>>(
    `/admin/listings/${id}/hide`
  )
}

/**
 * 管理员：物理删除一条信息（不可恢复）
 * DELETE /api/admin/listings/{id}
 *
 * 与用户端的 DELETE /api/listings/{id} 语义不同：
 *   - 用户端是软删除（status → 0，行仍在）
 *   - 这里是物理删除（DELETE FROM listing）
 * 前端应二次确认后再调
 */
export function physicalDeleteListing(id: number): Promise<ApiResult<null>>
{
  return request.delete<ApiResult<null>, ApiResult<null>>(
    `/admin/listings/${id}`
  )
}

// ============ 分类管理 ============

/**
 * 管理员：查询所有分类（含 status=0 被禁用的）
 * GET /api/admin/categories
 */
export function fetchAllCategories(): Promise<ApiResult<Category[]>>
{
  return request.get<ApiResult<Category[]>, ApiResult<Category[]>>('/admin/categories')
}

/**
 * 管理员：新建分类
 * POST /api/admin/categories
 */
export function createCategory(payload: CategoryPayload): Promise<ApiResult<Category>>
{
  return request.post<ApiResult<Category>, ApiResult<Category>>(
    '/admin/categories',
    payload
  )
}

/**
 * 管理员：更新分类
 * PUT /api/admin/categories/{id}
 */
export function updateCategory(
  id: number,
  payload: CategoryPayload
): Promise<ApiResult<Category>>
{
  return request.put<ApiResult<Category>, ApiResult<Category>>(
    `/admin/categories/${id}`,
    payload
  )
}

/**
 * 管理员：删除分类（软删除，status → 0）
 * DELETE /api/admin/categories/{id}
 *
 * 若还有活跃 listing（status != 0）引用此分类，后端会返回 400 + 提示消息
 */
export function deleteCategory(id: number): Promise<ApiResult<null>>
{
  return request.delete<ApiResult<null>, ApiResult<null>>(
    `/admin/categories/${id}`
  )
}

// ============ 统计 ============

/**
 * 管理员：拉取仪表板统计数据
 * GET /api/admin/statistics
 */
export function fetchStatistics(): Promise<ApiResult<Statistics>>
{
  return request.get<ApiResult<Statistics>, ApiResult<Statistics>>('/admin/statistics')
}
