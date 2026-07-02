import request from '@/utils/request'
// 复用 listing.ts 里已经定义好的 ApiResult 通用响应包装类型
import type { ApiResult } from '@/api/listing'

/**
 * 用户信息接口
 * 字段来自后端 User 实体（密码字段已在服务端抹除，前端永远拿不到）
 */
export interface User
{
  id: number
  username: string
  nickname: string | null
  contact: string | null
  role: number          // 0-普通用户, 1-管理员
  avatar: string | null
  status: number        // 0-禁用, 1-正常
  createTime: string
  lastLoginTime: string | null
}

/**
 * 注册请求参数
 * 字段与后端 RegisterRequest DTO 保持一致
 */
export interface RegisterParams
{
  username: string
  password: string
  nickname?: string
  contact?: string
}

/**
 * 登录请求参数
 */
export interface LoginParams
{
  username: string
  password: string
}

/**
 * 注册
 * 服务端返回新用户信息（不会自动登录，前端需要再调 login 或跳转登录页）
 */
export function register(params: RegisterParams): Promise<ApiResult<User>>
{
  // post<TResponseData, TReturn>：这两个泛型分别是响应体中 data 字段的类型 和 整个方法返回值
  // 由于响应拦截器已经把 axios 的 response 解包成 Result（{code, message, data}），
  // 两个泛型都写成 ApiResult<User>
  return request.post<ApiResult<User>, ApiResult<User>>('/auth/register', params)
}

/**
 * 登录
 * 成功后浏览器会自动收到 Set-Cookie: JSESSIONID=...，后续请求自动带上
 * axios 已配置 withCredentials: true，跨端口 Cookie 会正确保存/发送
 */
export function login(params: LoginParams): Promise<ApiResult<User>>
{
  return request.post<ApiResult<User>, ApiResult<User>>('/auth/login', params)
}

/**
 * 登出
 * 服务端销毁 Session；即使 401（本来就没登录）也当作成功处理
 */
export function logout(): Promise<ApiResult<void>>
{
  return request.post<ApiResult<void>, ApiResult<void>>('/auth/logout')
}

/**
 * 获取当前登录用户
 * 页面刷新后前端状态会丢，需要调这个接口用 JSESSIONID 还原用户身份
 * 未登录时后端返回 401，request 拦截器会抛错，调用方 catch 后置空即可
 *
 * silent: true —— 让 axios 拦截器不要弹全局错误提示
 * （"未登录"是这个接口的一种正常状态，不是需要提醒用户的错误）
 */
export function fetchCurrentUser(): Promise<ApiResult<User>>
{
  return request.get<ApiResult<User>, ApiResult<User>>('/auth/me', { silent: true })
}
