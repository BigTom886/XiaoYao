// defineStore：Pinia 提供的方法，用于定义一个"仓库"（跨组件共享的状态）
import { defineStore } from 'pinia'
// ref：Vue 3 的响应式引用
import { ref } from 'vue'

/**
 * 收藏状态仓库（Store）
 *
 * 收藏状态同时出现在三个地方：首页卡片、详情页、我的收藏页。
 * 服务端是权威，但"在 A 处收藏完、切到 B 处时 B 拿到的还是旧值" ——
 * 除非重新拉接口，而重新拉会闪烁、丢滚动位置、还得处理缓存一致性。
 *
 * 做法：只记"本次会话里被显式切换过"的信息 ID 及其状态，
 * 作为接口返回值的**覆盖层**。
 *
 * 为什么只记被切换过的 id、而不是缓存整个收藏列表：
 *   缓存整个列表要额外提供"我收藏了哪些 id"的接口、登录后拉一次，
 *   还得处理登出清理、跨设备同步 —— 为一颗心形的即时反馈，成本太高。
 *
 * 为什么用 Map 而不是普通对象：
 *   Map 能同时表达"已收藏"和"已取消"两种覆盖状态（值为 true / false），
 *   而普通对象里"键存在但值为 undefined"和"键不存在"很难区分。
 */
export const useFavoriteStore = defineStore('favorite', () =>
{
  /**
   * 被显式切换过的收藏状态：信息 ID → 是否已收藏
   */
  const overrides = ref<Map<number, boolean>>(new Map())

  /**
   * 记录一次收藏状态变更
   * @param id        信息 ID
   * @param favorited 变更后的状态（true=已收藏，false=已取消）
   */
  function setFavorited(id: number, favorited: boolean)
  {
    // 用新 Map 替换：Map 本身是响应式的，但 set 不会触发依赖更新，
    // 整体替换是 Vue 3 里让 Map 内容变化可被追踪的标准做法
    overrides.value = new Map(overrides.value).set(id, favorited)
  }

  /**
   * 取某个信息 ID 的有效收藏状态
   *
   * 优先级：本次会话切换过的值 > 接口返回的值
   *
   * @param id      信息 ID
   * @param fromApi 接口返回的 favorited（未登录时是 undefined）
   */
  function isFavorited(id: number, fromApi?: boolean): boolean
  {
    if (overrides.value.has(id))
    {
      return overrides.value.get(id) === true
    }
    return fromApi === true
  }

  /**
   * 清空覆盖层
   *
   * 登出时必须调用：留着会让下一个登录的人看到上一个用户的收藏心形 —— 这是数据泄漏。
   */
  function clear()
  {
    overrides.value = new Map()
  }

  return { overrides, setFavorited, isFavorited, clear }
})
