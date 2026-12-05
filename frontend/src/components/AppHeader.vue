<script setup lang="ts">
// computed：由响应式数据派生的计算值
// ref：把普通值包装成响应式引用
import { ref, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  PlusOutlined,
  DownOutlined,
  UnorderedListOutlined,
  SettingOutlined,
  LogoutOutlined,
  MenuOutlined,
  ShoppingOutlined,
  ShoppingCartOutlined,
  UserOutlined,
  LockOutlined,
  HeartOutlined
} from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import { confirmDialog } from '@/utils/confirm'
import ChangePasswordModal from '@/components/ChangePasswordModal.vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

/**
 * 手机端抽屉的开关状态
 * 只在 <768px 视口下可见的汉堡按钮控制它
 */
const drawerOpen = ref(false)

/**
 * 修改密码弹窗的开关
 * PC 下拉菜单和手机抽屉都能打开它
 */
const passwordModalOpen = ref(false)

/**
 * 展示用的显示名：优先昵称，其次用户名
 */
const displayName = computed(() =>
{
  return userStore.user?.nickname || userStore.user?.username || ''
})

/**
 * 用户头像：没设置时用昵称首字母做兜底
 */
const avatarText = computed(() =>
{
  const name = displayName.value
  return name ? name.charAt(0).toUpperCase() : ''
})

/**
 * 抽屉内点击导航项：先跳路由，再关抽屉（避免抽屉遮挡新页面）
 * PC 端下拉菜单不走这里
 */
function navigate(path: string)
{
  drawerOpen.value = false
  router.push(path)
}

/**
 * AntD 的下拉菜单通过 @click 抛出一个 info 对象（{ key, keyPath, item, domEvent }），
 * 不像 Element 那样直接把 command 字符串传进来，所以要先解出 key
 */
function handleCommand(info: { key: string | number })
{
  switch (String(info.key))
  {
    case 'my':
      router.push('/my')
      break
    case 'favorites':
      router.push('/favorites')
      break
    case 'admin':
      router.push('/admin')
      break
    case 'password':
      passwordModalOpen.value = true
      break
    case 'logout':
      handleLogout()
      break
  }
}

/**
 * "发布"下拉命令：区分售卖 / 求购
 */
function handlePublishCommand(info: { key: string | number })
{
  const key = String(info.key)
  if (key === 'sell') router.push('/publish')
  else if (key === 'wanted') router.push('/publish/wanted')
}

/**
 * 抽屉里的"修改密码"：先关抽屉再开弹窗
 *
 * 不关抽屉的话，弹窗会被压在抽屉后面（抽屉 z-index 更高），
 * 用户会看到"点了没反应"
 */
function openPasswordFromDrawer()
{
  drawerOpen.value = false
  passwordModalOpen.value = true
}

/**
 * 登出：先弹二次确认，避免误点
 *
 * confirmDialog 是我们对 AntD Modal.confirm 的封装 ——
 * 原生 API 只有回调、没有 Promise，直接 await 会立刻返回真值，
 * 导致"点取消也照样登出"。详见 utils/confirm.ts
 */
async function handleLogout()
{
  const confirmed = await confirmDialog('确定要登出吗？', {
    title: '提示',
    okText: '确定登出'
  })
  if (!confirmed) return

  await userStore.logout()
  message.success('已退出登录')
  drawerOpen.value = false
  router.push('/')
}
</script>

<template>
  <header class="header">
    <div class="header-inner container">
      <!-- Logo：点击回首页
           无障碍：
           - role="link" 告诉屏幕阅读器这是链接
           - tabindex="0" 让键盘 Tab 能到达（h1 本身不可 Tab）
           - @keydown.enter 让键盘用户回车也能触发（原生 <a> 不需要，但这里是 h1） -->
      <div
        class="logo"
        role="link"
        tabindex="0"
        aria-label="逍遥集市首页"
        @click="router.push('/')"
        @keydown.enter="router.push('/')"
      >
        <span class="logo-mark">逍</span>
        <span class="logo-text">逍遥集市</span>
      </div>

      <!-- ═══════════ PC 主导航 ═══════════ -->
      <nav class="main-nav hide-mobile" aria-label="主导航">
        <router-link to="/" class="nav-link" :class="{ active: route.path === '/' }">
          首页
        </router-link>
        <template v-if="userStore.isLoggedIn">
          <router-link to="/my" class="nav-link" :class="{ active: route.path === '/my' }">
            我的发布
          </router-link>
          <router-link
            to="/favorites"
            class="nav-link"
            :class="{ active: route.path === '/favorites' }"
          >
            我的收藏
          </router-link>
        </template>
      </nav>

      <!-- ═══════════ PC 水平导航（>=768px 显示） ═══════════ -->
      <!-- hide-mobile 是全局工具类：手机端 display: none -->
      <div class="pc-nav hide-mobile">
        <!-- 未登录：发布 + 登录 + 注册 -->
        <template v-if="!userStore.isLoggedIn">
          <a-dropdown :trigger="['click']">
            <a-button type="primary" class="btn-gradient">
              <PlusOutlined />
              <span>发布</span>
              <DownOutlined class="arrow" />
            </a-button>
            <template #overlay>
              <a-menu @click="handlePublishCommand">
                <a-menu-item key="sell">发布售卖</a-menu-item>
                <a-menu-item key="wanted">发布求购</a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
          <a-button @click="router.push('/login')">登录</a-button>
          <a-button @click="router.push('/register')">注册</a-button>
        </template>

        <!-- 已登录：发布 + 用户下拉 -->
        <template v-else>
          <a-dropdown :trigger="['click']">
            <a-button type="primary" class="btn-gradient">
              <PlusOutlined />
              <span>发布</span>
              <DownOutlined class="arrow" />
            </a-button>
            <template #overlay>
              <a-menu @click="handlePublishCommand">
                <a-menu-item key="sell">发布售卖</a-menu-item>
                <a-menu-item key="wanted">发布求购</a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>

          <a-dropdown :trigger="['click']">
            <div class="user-trigger">
              <a-avatar :size="32" class="avatar">{{ avatarText }}</a-avatar>
              <span class="username">{{ displayName }}</span>
              <DownOutlined class="arrow" />
            </div>
            <template #overlay>
              <a-menu @click="handleCommand">
                <a-menu-item key="my">
                  <UnorderedListOutlined />
                  我的信息
                </a-menu-item>
                <a-menu-item key="favorites">
                  <HeartOutlined />
                  我的收藏
                </a-menu-item>
                <a-menu-item v-if="userStore.isAdmin" key="admin">
                  <SettingOutlined />
                  管理后台
                </a-menu-item>
                <a-menu-item key="password">
                  <LockOutlined />
                  修改密码
                </a-menu-item>
                <a-menu-divider />
                <a-menu-item key="logout">
                  <LogoutOutlined />
                  退出登录
                </a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
        </template>
      </div>

      <!-- ═══════════ 手机汉堡按钮（<768px 显示） ═══════════ -->
      <!-- only-mobile 是全局工具类：>=768px 时隐藏 -->
      <!-- aria-label：无障碍标签，屏幕阅读器会朗读，非视力用户可以理解按钮用途 -->
      <button
        class="hamburger only-mobile touch-target"
        aria-label="打开菜单"
        @click="drawerOpen = true"
      >
        <MenuOutlined :style="{ fontSize: '20px' }" />
      </button>
    </div>

    <!-- ═══════════ 手机抽屉：从右侧滑入 ═══════════ -->
    <!-- a-drawer：Ant Design 抽屉组件
         - v-model:open 双向绑定开关（v4 用 open，不是 visible）
         - placement="right" 从右侧滑入
         - :width 抽屉宽度 -->
    <a-drawer
      v-model:open="drawerOpen"
      placement="right"
      :width="280"
      :closable="false"
      :body-style="{ padding: '0' }"
      class="mobile-drawer"
    >
      <div class="drawer-content">
        <!-- 头部：显示用户信息（已登录）或访客提示 -->
        <div v-if="userStore.isLoggedIn" class="drawer-header">
          <a-avatar :size="48" class="avatar">{{ avatarText }}</a-avatar>
          <div class="user-info">
            <div class="user-name">{{ displayName }}</div>
            <div class="user-role">{{ userStore.isAdmin ? '管理员' : '普通用户' }}</div>
          </div>
        </div>
        <div v-else class="drawer-header guest">
          <div class="user-info">
            <div class="user-name">未登录</div>
            <div class="user-role">登录后即可发布信息</div>
          </div>
        </div>

        <div class="drawer-divider" />

        <!-- 发布区（登录/未登录都能看到，未登录点后被路由守卫拦到登录页） -->
        <div class="drawer-section-title">发布信息</div>
        <button class="drawer-item" @click="navigate('/publish')">
          <ShoppingOutlined class="drawer-icon" />
          <span>发布售卖</span>
        </button>
        <button class="drawer-item" @click="navigate('/publish/wanted')">
          <ShoppingCartOutlined class="drawer-icon" />
          <span>发布求购</span>
        </button>

        <div class="drawer-divider" />

        <!-- 已登录用户菜单 -->
        <template v-if="userStore.isLoggedIn">
          <div class="drawer-section-title">我的</div>
          <button class="drawer-item" @click="navigate('/my')">
            <UnorderedListOutlined class="drawer-icon" />
            <span>我的信息</span>
          </button>
          <button class="drawer-item" @click="navigate('/favorites')">
            <HeartOutlined class="drawer-icon" />
            <span>我的收藏</span>
          </button>
          <button
            v-if="userStore.isAdmin"
            class="drawer-item"
            @click="navigate('/admin')"
          >
            <SettingOutlined class="drawer-icon" />
            <span>管理后台</span>
          </button>
          <button class="drawer-item" @click="openPasswordFromDrawer">
            <LockOutlined class="drawer-icon" />
            <span>修改密码</span>
          </button>
          <button class="drawer-item danger" @click="handleLogout">
            <LogoutOutlined class="drawer-icon" />
            <span>退出登录</span>
          </button>
        </template>

        <!-- 未登录：登录 / 注册 -->
        <template v-else>
          <div class="drawer-section-title">账户</div>
          <button class="drawer-item" @click="navigate('/login')">
            <UserOutlined class="drawer-icon" />
            <span>登录</span>
          </button>
          <button class="drawer-item" @click="navigate('/register')">
            <PlusOutlined class="drawer-icon" />
            <span>注册新账号</span>
          </button>
        </template>
      </div>
    </a-drawer>

    <!-- 修改密码弹窗：放在 header 内，PC 下拉菜单和手机抽屉共用同一个实例 -->
    <ChangePasswordModal v-model:open="passwordModalOpen" />
  </header>
</template>

<style scoped lang="scss">
// @use：SCSS 现代模块导入，加载响应式 mixin
@use "@/assets/styles/responsive" as *;

.header
{
    /* 毛玻璃顶栏：滚动时内容从下面透出来，比纯白底更有层次 */
    background: rgba(255, 255, 255, 0.82);
    backdrop-filter: saturate(180%) blur(14px);
    -webkit-backdrop-filter: saturate(180%) blur(14px);
    border-bottom: 1px solid var(--border-lighter);
    position: sticky;
    top: 0;
    z-index: 100;
}

/* .container 已提供 max-width 1200px + 自动居中；这里只补上高度和 flex 布局 */
.header-inner
{
    height: var(--header-height);
    display: flex;
    align-items: center;
    gap: 32px;

    @include mobile
    {
        height: 58px;
        gap: 12px;
        justify-content: space-between;
    }
}

/* ═══════════ Logo ═══════════ */
.logo
{
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
    user-select: none;
    flex-shrink: 0;
}

.logo-mark
{
    width: 36px;
    height: 36px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    border-radius: 11px;
    background: var(--gradient-brand);
    box-shadow: var(--shadow-glow);
    color: #fff;
    font-size: 19px;
    font-weight: 700;
    line-height: 1;
}

.logo-text
{
    font-size: 20px;
    font-weight: 700;
    letter-spacing: 0.02em;
    color: var(--text-primary);
}

@include mobile
{
    .logo-mark
    {
        width: 32px;
        height: 32px;
        font-size: 17px;
        border-radius: 10px;
    }

    .logo-text
    {
        font-size: 18px;
    }
}

/* ═══════════ PC 主导航 ═══════════ */
.main-nav
{
    display: flex;
    align-items: center;
    gap: 4px;
    flex: 1;
}

.nav-link
{
    position: relative;
    padding: 8px 14px;
    border-radius: var(--radius-pill);
    color: var(--text-regular);
    font-size: 15px;
    font-weight: 500;
    text-decoration: none;
    transition: color 0.2s, background 0.2s;

    &:hover
    {
        color: var(--color-primary-strong);
        background: var(--color-primary-soft);
    }

    &.active
    {
        color: var(--color-primary-strong);
        background: var(--color-primary-soft);
        font-weight: 600;
    }
}

/* ═══════════ PC 右侧操作区 ═══════════ */
.pc-nav
{
    display: flex;
    align-items: center;
    gap: 10px;
    margin-left: auto;
}

/* 下拉触发器里的图标与文字之间留一点间距 */
.pc-nav :deep(.ant-btn > .anticon + span)
{
    margin-inline-start: 6px;
}

.user-trigger
{
    display: flex;
    align-items: center;
    gap: 8px;
    cursor: pointer;
    padding: 4px 10px 4px 4px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--border-lighter);
    background: #fff;
    transition: border-color 0.2s, box-shadow 0.2s;

    &:hover
    {
        border-color: #c7d2fe;
        box-shadow: 0 4px 14px -6px rgba(99, 102, 241, 0.35);
    }
}

.avatar
{
    background: var(--gradient-brand);
    color: #fff;
    font-weight: 600;
    font-size: 14px;
}

.username
{
    color: var(--text-primary);
    font-size: 14px;
    max-width: 100px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.arrow
{
    color: var(--text-secondary);
    font-size: 12px;
}

/* ═══════════ 手机汉堡按钮 ═══════════ */
.hamburger
{
    /* 去掉浏览器默认按钮样式：border/background/outline
       让它看起来像"图标+可点击"，靠 touch-target 保证 44x44 触摸区域 */
    background: transparent;
    border: none;
    padding: 8px;
    cursor: pointer;
    color: var(--text-primary);
    border-radius: var(--radius-sm);
    display: flex;
    align-items: center;
    justify-content: center;
    transition: background 0.2s;

    &:hover, &:active
    {
        background: var(--bg-page);
    }
}

/* ═══════════ 抽屉内部 ═══════════ */
.drawer-content
{
    display: flex;
    flex-direction: column;
    height: 100%;
}

.drawer-header
{
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 24px 20px;
    background: var(--gradient-brand);
    color: #fff;

    &.guest
    {
        background: linear-gradient(135deg, var(--text-secondary) 0%, #b1b3b8 100%);
    }

    .avatar
    {
        background: rgba(255, 255, 255, 0.25);
        color: #fff;
        font-size: 18px;
        flex-shrink: 0;
    }
}

.user-info
{
    flex: 1;
    min-width: 0;

    .user-name
    {
        font-size: 16px;
        font-weight: 600;
        line-height: 1.2;
        margin-bottom: 4px;

        /* 单行省略：昵称过长时截断 */
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
    }

    .user-role
    {
        font-size: 12px;
        opacity: 0.85;
    }
}

.drawer-divider
{
    height: 1px;
    background: var(--border-lighter);
    margin: 8px 0;
}

.drawer-section-title
{
    padding: 12px 20px 6px;
    color: var(--text-secondary);
    font-size: 12px;
}

.drawer-item
{
    /* 重置 button 默认样式，让它像一个可点击的行 */
    all: unset;
    box-sizing: border-box;
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 14px 20px;
    /* 触摸目标高度不能小于 44px */
    min-height: 44px;
    color: var(--text-primary);
    font-size: 15px;
    cursor: pointer;
    transition: background 0.15s;

    &:hover, &:active
    {
        background: var(--bg-page);
    }

    &.danger
    {
        color: var(--color-danger);
    }
}

/* 抽屉项里的图标（AntD 图标渲染成 <span class="anticon">） */
.drawer-icon
{
    font-size: 18px;
    color: var(--text-secondary);
    flex-shrink: 0;
}

.drawer-item.danger .drawer-icon
{
    color: var(--color-danger);
}
</style>
