// createRouter：Vue Router 提供的路由创建函数
// createWebHistory：使用浏览器 History API 实现无 # 号的 URL 模式（如 /login 而非 /#/login）
import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

/**
 * 路由表：定义 URL 路径与页面组件的映射关系
 *
 * component: () => import('...') 是"懒加载"写法
 *   - 首次访问该路由时才下载对应的 JS 代码
 *   - 好处：首页加载更快（不用一次性下载所有页面的代码）
 *
 * meta 字段：给路由挂载额外信息，可在路由守卫中读取
 *   - requiresAuth: 是否必须登录
 *   - requiresAdmin: 是否必须管理员
 */
const router = createRouter({
  // 使用 HTML5 History 模式（URL 干净，需要服务器配合处理刷新 404）
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'Home',
      component: () => import('@/views/home/ListingList.vue')
    },
    {
      path: '/listing/:id',   // 动态参数 :id，可通过 route.params.id 取到
      name: 'ListingDetail',
      component: () => import('@/views/listing/ListingDetail.vue')
    },
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/auth/Login.vue'),
      // hideHeader：由 App.vue 读取，控制不渲染全局导航栏（登录页自己有独立排版）
      meta: { hideHeader: true }
    },
    {
      path: '/register',
      name: 'Register',
      component: () => import('@/views/auth/Register.vue'),
      meta: { hideHeader: true }
    },
    {
      path: '/publish',
      name: 'Publish',
      component: () => import('@/views/listing/Publish.vue'),
      meta: { requiresAuth: true }
    },
    {
      path: '/publish/wanted',
      name: 'PublishWanted',
      component: () => import('@/views/listing/CreateWanted.vue'),
      meta: { requiresAuth: true }
    },
    {
      path: '/my',
      name: 'MyListings',
      component: () => import('@/views/user/MyListings.vue'),
      meta: { requiresAuth: true }
    },
    {
      path: '/admin',
      // 嵌套路由：/admin 挂 AdminLayout（提供侧栏），子路由渲染进 AdminLayout 里的 <router-view>
      component: () => import('@/views/admin/AdminLayout.vue'),
      // meta 会被子路由继承，所以子路由不需要重复写 requiresAdmin
      meta: { requiresAuth: true, requiresAdmin: true },
      children: [
        {
          // path: '' 表示与父路径完全一致时匹配（即访问 /admin 时）
          path: '',
          name: 'AdminDashboard',
          component: () => import('@/views/admin/Dashboard.vue')
        },
        {
          path: 'listings',
          name: 'AdminListings',
          component: () => import('@/views/admin/ListingManage.vue')
        },
        {
          path: 'categories',
          name: 'AdminCategories',
          component: () => import('@/views/admin/CategoryManage.vue')
        }
      ]
    }
  ]
})

/**
 * 全局前置路由守卫：每次跳转前都会执行
 *
 * 参数：
 *   to：要去的目标路由
 *   from：来源路由
 *   next：放行/拦截的回调（next() 放行、next('/xxx') 重定向）
 */
router.beforeEach(async (to, from, next) =>
{
  const userStore = useUserStore()

  // 未获取过用户信息、且目标页面又"关心登录态"时，才去探测
  //   - 登录/注册页面 (hideHeader) 无所谓当前是否登录，跳过探测省一次请求
  //   - 首页不校验登录也能访问，但导航栏需要根据登录态渲染，所以仍要探测
  const shouldProbe = !userStore.isLoggedIn && !to.meta.hideHeader
  if (shouldProbe)
  {
    await userStore.fetchUser()
  }

  // 需要登录但未登录 → 跳到登录页，并把当前目标塞进 redirect 参数
  if (to.meta.requiresAuth && !userStore.isLoggedIn)
  {
    next({ path: '/login', query: { redirect: to.fullPath } })
    return
  }

  // 需要管理员但不是管理员 → 跳回首页
  if (to.meta.requiresAdmin && !userStore.isAdmin)
  {
    next('/')
    return
  }

  // 满足所有条件 → 放行
  next()
})

export default router
