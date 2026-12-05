// defineStore：Pinia 提供的方法，用于定义一个"仓库"（跨组件共享的状态）
import { defineStore } from 'pinia'
// ref：Vue 3 的响应式引用，包装基本类型使其能被追踪变化
// computed：Vue 3 的计算属性，依赖变化时自动重新计算
import { ref, computed } from 'vue'
// 从 API 层引入用户类型和请求函数，避免在这里再定义一次 User
import {
  fetchCurrentUser,
  logout as logoutApi,
  type User
} from '@/api/auth'
// 收藏状态仓库：登出时必须一起清空，否则下一个登录的人会看到上一个用户的收藏心形
import { useFavoriteStore } from '@/stores/favorite'

// 重新导出 User 类型，方便老代码用 `import { UserInfo } from '@/stores/user'`
// 但推荐后续新代码直接 import { User } from '@/api/auth'
export type UserInfo = User

/**
 * 用户状态仓库（Store）
 *
 * 第一个参数 'user' 是仓库的唯一 ID，全局不能重复
 * 第二个参数是"组合式"写法：像写 Vue 组件一样定义状态和方法
 */
export const useUserStore = defineStore('user', () =>
{
  // state：当前登录的用户信息，未登录时为 null
  const user = ref<User | null>(null)

  // 派生状态：是否已登录（user 变化时自动重新计算）
  const isLoggedIn = computed(() => user.value !== null)

  // 派生状态：是否是管理员
  const isAdmin = computed(() => user.value?.role === 1)

  /**
   * 从后端获取当前登录用户信息
   * 页面刷新后 Pinia 状态会丢失，需要通过 Session Cookie 重新拉取
   */
  async function fetchUser()
  {
    try
    {
      const res = await fetchCurrentUser()
      user.value = res.data
    }
    catch
    {
      // 请求失败通常意味着未登录，把状态置空即可
      user.value = null
    }
  }

  /**
   * 登录成功后调用，把用户信息保存到状态
   */
  function setUser(info: User)
  {
    user.value = info
  }

  /**
   * 登出：调用后端接口销毁 Session，同时清空前端状态
   *
   * 错误处理策略：**永远不向调用方抛错**
   *   - 后端失败（网络断/500/session 已过期返回 401）也照样清空本地状态
   *   - 从用户视角看，"点了登出 → 就是登出了"，让 caller 无需 try/catch
   *   - 后端的 session 会随 Cookie 过期或下次登录被覆盖，即使这次没销毁也无害
   */
  async function logout()
  {
    try
    {
      await logoutApi()
    }
    catch (e)
    {
      // 打印到 console 便于调试；不再向上抛
      console.warn('登出 API 失败，仍继续清空本地状态：', e)
    }
    user.value = null
    // 收藏覆盖层同样属于"这个用户的私有状态"，必须一起清掉。
    // 留着的话，下一个登录的人会看到上一个用户收藏过的信息（数据泄漏）。
    useFavoriteStore().clear()
  }

  // 返回的字段/方法才能被外部使用（相当于 export）
  return { user, isLoggedIn, isAdmin, fetchUser, setUser, logout }
})
