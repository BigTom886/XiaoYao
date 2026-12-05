import request from '@/utils/request'
import type { ApiResult, ListingSummary, PageResult } from '@/api/listing'

/**
 * 用户公开主页数据（对应后端 UserProfileVO）
 *
 * 注意这里没有 username / contact ——
 * 登录名和联系方式属于隐私，后端不会在主页接口里返回，前端类型也不该假装有。
 */
export interface UserProfile
{
  id: number
  nickname: string          // 昵称为空时后端回退成用户名
  avatar: string | null
  createTime: string        // 注册时间
  listingCount: number      // 公开可见的信息数量
  recentListings: ListingSummary[]  // 最近若干条，首屏直接渲染
}

/**
 * 获取用户公开主页
 * 无需登录
 */
export function fetchUserProfile(id: number): Promise<ApiResult<UserProfile>>
{
  return request.get<ApiResult<UserProfile>, ApiResult<UserProfile>>(`/users/${id}`)
}

/**
 * 分页获取某个用户公开发布的信息
 * 用于主页的"加载更多"
 */
export function fetchUserListings(
  id: number,
  page: number = 1,
  size: number = 12
): Promise<ApiResult<PageResult<ListingSummary>>>
{
  return request.get<ApiResult<PageResult<ListingSummary>>, ApiResult<PageResult<ListingSummary>>>(
    `/users/${id}/listings`,
    { params: { page, size } }
  )
}
