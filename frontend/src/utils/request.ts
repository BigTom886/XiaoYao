// Axios：Node/浏览器通用的 HTTP 客户端库，封装了 XMLHttpRequest/fetch，用法比原生更简洁
import axios, { type InternalAxiosRequestConfig } from 'axios'
// Ant Design Vue 的全局轻提示。
// 注意它是函数式 API（message.success(...)），不是组件，也不需要在模板里挂载
import { message } from 'ant-design-vue'

/**
 * 扩展 axios 请求配置：加一个 silent 字段
 * 调用方可以传 { silent: true } 来跳过错误弹窗（自己处理错误）
 * 典型场景：探测"是否登录"的请求，未登录不该弹提示
 */
declare module 'axios'
{
  export interface AxiosRequestConfig
  {
    silent?: boolean
  }
}

/**
 * 创建 Axios 实例（而不是直接用全局 axios）
 * 好处：可以配置一套只针对本项目的默认参数，不影响其他可能存在的 axios 使用
 */
const request = axios.create({
  // 所有请求的 URL 前缀，最终请求变成 http://localhost:8080/api/xxx
  // 由于 vite.config.ts 里配了代理，实际前端只需要发到 /api/xxx，Vite 会转发到后端
  baseURL: '/api',
  // 超时时间：30 秒未响应视为失败
  timeout: 30000,
  // 允许跨域请求携带 Cookie（Session 认证必需，配合后端 CORS 的 allowCredentials: true）
  withCredentials: true
})

/**
 * 请求拦截器：所有请求发出前都会先经过这里
 * 可以在这里统一添加 token、修改请求头、打日志等
 */
request.interceptors.request.use(
  (config: InternalAxiosRequestConfig) =>
  {
    // 目前不需要额外处理，直接放行
    return config
  },
  (error) =>
  {
    return Promise.reject(error)
  }
)

/**
 * 响应拦截器：所有响应回来后都会先经过这里
 * 在这里统一解包 Result 结构、统一错误提示
 */
request.interceptors.response.use(
  // 第一个函数：HTTP 状态码 2xx 时执行（后端成功返回）
  (response) =>
  {
    // response.data 就是后端返回的 Result 对象 { code, message, data }
    const data = response.data

    // 防御性兜底：空 body 的 2xx 视为成功
    //   - 有些 endpoint（如 Spring Security 的默认 logoutSuccessHandler）
    //     可能只 setStatus 不写 body，导致 data 是 '' 或 null
    //   - 语义上 HTTP 2xx 已表明请求成功，前端没必要因为空 body 报错
    if (data === '' || data === null || data === undefined)
    {
      return { code: 200, message: '', data: null } as unknown as typeof response
    }

    // 业务失败：code 不是 200
    if (data.code !== 200)
    {
      if (!response.config.silent)
      {
        message.error(data.message || '请求失败')
      }
      return Promise.reject(new Error(data.message))
    }
    // 业务成功：直接返回整个 Result，业务代码可以取 data 用
    return data
  },
  // 第二个函数：HTTP 状态码非 2xx 时执行（网络错误、401、500 等）
  (error) =>
  {
    // silent 请求：调用方自己处理错误，不弹全局 message
    const silent = error.config?.silent
    if (!silent)
    {
      const status = error.response?.status
      if (status === 401)
      {
        message.error('请先登录')
      }
      else if (status === 403)
      {
        message.error('没有权限')
      }
      else
      {
        message.error(error.response?.data?.message || '网络错误')
      }
    }
    return Promise.reject(error)
  }
)

export default request
