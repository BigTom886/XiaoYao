// 管理后台专用 API 层
// 所有函数最终请求路径都以 /api/admin 开头，SecurityConfig 强制要求 ROLE_ADMIN
// 非管理员调用会被后端拦下（403），拦截器会弹提示

import request from '@/utils/request'
import type { User } from '@/api/auth'
import type {
  ApiResult,
  Category,
  ListingSummary,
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
): Promise<ApiResult<PageResult<ListingSummary>>>
{
  return request.get<ApiResult<PageResult<ListingSummary>>, ApiResult<PageResult<ListingSummary>>>(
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

// ============ 用户管理 ============

/**
 * 后台用户列表项
 *
 * 直接复用登录态的 User 类型：字段与后端 AdminUserVO 完全一致，
 * 且同样不含 password（密码在服务端就被排除在 VO 之外）。
 */
export type AdminUser = User

/**
 * 管理员查询用户的筛选参数
 * 所有字段都可选，undefined 会被 axios 自动跳过
 */
export interface AdminUserQuery
{
  /** 同时匹配用户名和昵称 */
  keyword?: string
  /** 0-禁用，1-正常 */
  status?: number
  /** 0-普通用户，1-管理员 */
  role?: number
  page?: number
  size?: number
}

/**
 * 管理员：分页查询用户
 * GET /api/admin/users
 */
export function fetchAdminUsers(
  params: AdminUserQuery = {}
): Promise<ApiResult<PageResult<AdminUser>>>
{
  return request.get<ApiResult<PageResult<AdminUser>>, ApiResult<PageResult<AdminUser>>>(
    '/admin/users',
    { params }
  )
}

/**
 * 管理员：启用 / 禁用用户
 * PUT /api/admin/users/{id}/status
 *
 * status：0-禁用，1-正常（与 listing 的状态语义不同）
 * 注意：禁用只阻止该用户后续登录，已登录的会话仍有效直到过期
 */
export function updateUserStatus(
  id: number,
  status: number
): Promise<ApiResult<null>>
{
  return request.put<ApiResult<null>, ApiResult<null>>(
    `/admin/users/${id}/status`,
    { status }
  )
}

/**
 * 管理员：重置用户密码（无需原密码）
 * PUT /api/admin/users/{id}/password
 *
 * 重置后不会强制目标用户下线，现有会话仍然有效
 */
export function resetUserPassword(
  id: number,
  newPassword: string
): Promise<ApiResult<null>>
{
  return request.put<ApiResult<null>, ApiResult<null>>(
    `/admin/users/${id}/password`,
    { newPassword }
  )
}
