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
 *   - title: 浏览器标签页标题。声明式地放在这里，而不是每个页面各写一次
 *            （详情页的标题是动态的，由组件自己覆盖，见 ListingDetail.vue）
 */
const router = createRouter({
  // 使用 HTML5 History 模式（URL 干净，需要服务器配合处理刷新 404）
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'Home',
      component: () => import('@/views/home/ListingList.vue'),
      meta: { title: '首页' }
    },
    {
      path: '/listing/:id',   // 动态参数 :id，可通过 route.params.id 取到
      name: 'ListingDetail',
      component: () => import('@/views/listing/ListingDetail.vue'),
      // 占位标题：页面数据加载出来后，组件会把信息标题拼上去
      meta: { title: '信息详情' }
    },
    {
      path: '/listing/:id/edit',
      name: 'EditListing',
      component: () => import('@/views/listing/EditListing.vue'),
      // 必须登录：路由守卫会带上 redirect，登录后自动跳回来
      meta: { requiresAuth: true, title: '编辑信息' }
    },
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/auth/Login.vue'),
      // hideHeader：由 App.vue 读取，控制不渲染全局导航栏（登录页自己有独立排版）
      meta: { hideHeader: true, title: '登录' }
    },
    {
      path: '/register',
      name: 'Register',
      component: () => import('@/views/auth/Register.vue'),
      meta: { hideHeader: true, title: '注册' }
    },
    {
      path: '/publish',
      name: 'Publish',
      component: () => import('@/views/listing/Publish.vue'),
      meta: { requiresAuth: true, title: '发布售卖信息' }
    },
    {
      path: '/publish/wanted',
      name: 'PublishWanted',
      component: () => import('@/views/listing/CreateWanted.vue'),
      meta: { requiresAuth: true, title: '发布求购信息' }
    },
    {
      path: '/my',
      name: 'MyListings',
      component: () => import('@/views/user/MyListings.vue'),
      meta: { requiresAuth: true, title: '我的发布' }
    },
    {
      // 我的收藏：必须登录（后端 GET /api/listings/favorites 同样要求登录）
      path: '/favorites',
      name: 'MyFavorites',
      component: () => import('@/views/user/MyFavorites.vue'),
      meta: { requiresAuth: true, title: '我的收藏' }
    },
    {
      // 用户公开主页：游客也能看（判断卖家靠不靠谱是未登录用户也需要的能力）
      path: '/user/:id',
      name: 'UserProfile',
      component: () => import('@/views/user/UserProfile.vue'),
      // 标题会在数据加载后替换成"某某的主页"
      meta: { title: '用户主页' }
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
          component: () => import('@/views/admin/Dashboard.vue'),
          meta: { title: '管理后台' }
        },
        {
          path: 'listings',
          name: 'AdminListings',
          component: () => import('@/views/admin/ListingManage.vue'),
          meta: { title: '信息管理' }
        },
        {
          path: 'categories',
          name: 'AdminCategories',
          component: () => import('@/views/admin/CategoryManage.vue'),
          meta: { title: '分类管理' }
        },
        {
          path: 'users',
          name: 'AdminUsers',
          component: () => import('@/views/admin/UserManage.vue'),
          meta: { title: '用户管理' }
        }
      ]
    },
    {
      // 通配路由：必须放在最后，前面所有路径都没匹配上时才轮到它
      // :pathMatch(.*)* 是 vue-router 4 的语法，(.*) 表示"任意字符"，
      // 末尾的 * 让它能匹配多段路径（如 /a/b/c）
      //
      // 不加这条的话，访问不存在的地址会渲染成空白页 ——
      // 用户看到一片白，既不知道发生了什么事，也没有路可以走
      path: '/:pathMatch(.*)*',
      name: 'NotFound',
      component: () => import('@/views/NotFound.vue'),
      meta: { title: '页面不存在' }
    }
  ]
})

/**
 * 站点名，拼在页面标题后面
 * 抽成常量是为了改的时候只改一处
 */
const SITE_NAME = '逍遥 - 游戏交易集市'

/**
 * 全局前置路由守卫：每次跳转前都会执行
 *
 * 参数：
 *   to：要去的目标路由
 *   _from：来源路由（本守卫用不到，加下划线前缀避免 TS 的 noUnusedParameters 报警）
 *   next：放行/拦截的回调（next() 放行、next('/xxx') 重定向）
 */
router.beforeEach(async (to, _from, next) =>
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

/**
 * 全局后置钩子：导航完成之后统一设置标签页标题（tasks.md T075）
 *
 * 为什么放在 afterEach 而不是 beforeEach：
 *   beforeEach 里页面还没切过去，标题会先变、内容后到，观感上会闪一下。
 *
 * 为什么统一在这里做而不是每个页面各写一次：
 *   20 个页面各写一次 document.title，必然有几个漏掉 ——
 *   漏掉的那些在浏览器标签页上显示的还是上一个页面的名字，
 *   用户开了一排标签就分不清哪个是哪个。
 *
 * 详情页是唯一例外：它的标题要等接口返回才知道，所以组件加载完会自己再覆盖一次。
 */
router.afterEach((to) =>
{
  const title = to.meta.title as string | undefined
  document.title = title ? `${title} - ${SITE_NAME}` : SITE_NAME
})

export default router
