<script setup lang="ts">
// computed：由响应式数据派生的计算值
// ref：把普通值包装成响应式引用
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

/**
 * 手机端抽屉的开关状态
 * 只在 <768px 视口下可见的汉堡按钮控制它
 */
const drawerOpen = ref(false)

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
 * PC 用户菜单命令处理
 */
async function handleCommand(command: string)
{
  switch (command)
  {
    case 'my':
      router.push('/my')
      break
    case 'admin':
      router.push('/admin')
      break
    case 'logout':
      await handleLogout()
      break
  }
}

/**
 * "发布"下拉命令：区分售卖 / 求购
 */
function handlePublishCommand(command: string)
{
  if (command === 'sell') router.push('/publish')
  else if (command === 'wanted') router.push('/publish/wanted')
}

/**
 * 登出：先弹二次确认，避免误点
 * ElMessageBox.confirm 返回 Promise，取消时 reject（用 catch 吞掉）
 */
async function handleLogout()
{
  try
  {
    await ElMessageBox.confirm('确定要登出吗？', '提示', {
      confirmButtonText: '确定登出',
      cancelButtonText: '取消',
      type: 'warning'
    })
  }
  catch
  {
    return
  }

  await userStore.logout()
  ElMessage.success('已退出登录')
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
      <h1
        class="logo"
        role="link"
        tabindex="0"
        aria-label="逍遥集市首页"
        @click="router.push('/')"
        @keydown.enter="router.push('/')"
      >
        逍遥集市
      </h1>

      <!-- ═══════════ PC 水平导航（>=768px 显示） ═══════════ -->
      <!-- hide-mobile 是全局工具类：手机端 display: none -->
      <div class="pc-nav hide-mobile">
        <!-- 未登录：发布 + 登录 + 注册 -->
        <template v-if="!userStore.isLoggedIn">
          <el-dropdown trigger="click" @command="handlePublishCommand">
            <el-button type="primary">
              <el-icon><Plus /></el-icon>
              <span>发布</span>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="sell">发布售卖</el-dropdown-item>
                <el-dropdown-item command="wanted">发布求购</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button @click="router.push('/login')">登录</el-button>
          <el-button @click="router.push('/register')">注册</el-button>
        </template>

        <!-- 已登录：发布 + 用户下拉 -->
        <template v-else>
          <el-dropdown trigger="click" @command="handlePublishCommand">
            <el-button type="primary">
              <el-icon><Plus /></el-icon>
              <span>发布</span>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="sell">发布售卖</el-dropdown-item>
                <el-dropdown-item command="wanted">发布求购</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <el-dropdown trigger="click" @command="handleCommand">
            <div class="user-trigger">
              <el-avatar :size="32" class="avatar">{{ avatarText }}</el-avatar>
              <span class="username">{{ displayName }}</span>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="my">
                  <el-icon><List /></el-icon>
                  我的信息
                </el-dropdown-item>
                <el-dropdown-item v-if="userStore.isAdmin" command="admin">
                  <el-icon><Setting /></el-icon>
                  管理后台
                </el-dropdown-item>
                <el-dropdown-item divided command="logout">
                  <el-icon><SwitchButton /></el-icon>
                  退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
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
        <el-icon :size="24"><Menu /></el-icon>
      </button>
    </div>

    <!-- ═══════════ 手机抽屉：从右侧滑入 ═══════════ -->
    <!-- el-drawer：Element Plus 抽屉组件
         - v-model 双向绑定开关
         - direction="rtl" 从右向左滑入（left/right/top/bottom 都行）
         - size="280px" 抽屉宽度，占据屏幕右侧一小半 -->
    <el-drawer
      v-model="drawerOpen"
      direction="rtl"
      size="280px"
      :with-header="false"
      class="mobile-drawer"
    >
      <div class="drawer-content">
        <!-- 头部：显示用户信息（已登录）或访客提示 -->
        <div v-if="userStore.isLoggedIn" class="drawer-header">
          <el-avatar :size="48" class="avatar">{{ avatarText }}</el-avatar>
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
          <el-icon><Sell /></el-icon>
          <span>发布售卖</span>
        </button>
        <button class="drawer-item" @click="navigate('/publish/wanted')">
          <el-icon><ShoppingCart /></el-icon>
          <span>发布求购</span>
        </button>

        <div class="drawer-divider" />

        <!-- 已登录用户菜单 -->
        <template v-if="userStore.isLoggedIn">
          <div class="drawer-section-title">我的</div>
          <button class="drawer-item" @click="navigate('/my')">
            <el-icon><List /></el-icon>
            <span>我的信息</span>
          </button>
          <button
            v-if="userStore.isAdmin"
            class="drawer-item"
            @click="navigate('/admin')"
          >
            <el-icon><Setting /></el-icon>
            <span>管理后台</span>
          </button>
          <button class="drawer-item danger" @click="handleLogout">
            <el-icon><SwitchButton /></el-icon>
            <span>退出登录</span>
          </button>
        </template>

        <!-- 未登录：登录 / 注册 -->
        <template v-else>
          <div class="drawer-section-title">账户</div>
          <button class="drawer-item" @click="navigate('/login')">
            <el-icon><User /></el-icon>
            <span>登录</span>
          </button>
          <button class="drawer-item" @click="navigate('/register')">
            <el-icon><Plus /></el-icon>
            <span>注册新账号</span>
          </button>
        </template>
      </div>
    </el-drawer>
  </header>
</template>

<style scoped lang="scss">
// @use：SCSS 现代模块导入，加载响应式 mixin
@use "@/assets/styles/responsive" as *;

.header
{
    background: var(--bg-card);
    box-shadow: var(--shadow-sm);
    position: sticky;
    top: 0;
    z-index: 100;
}

/* .container 已提供 max-width 1200px + 自动居中；这里只补上上下 padding 和 flex 布局 */
.header-inner
{
    padding-top: 12px;
    padding-bottom: 12px;
    display: flex;
    align-items: center;
    justify-content: space-between;

    @include mobile
    {
        padding-top: 10px;
        padding-bottom: 10px;
    }
}

.logo
{
    font-size: 22px;
    color: var(--color-primary);
    cursor: pointer;
    user-select: none;
    margin: 0;

    @include mobile
    {
        font-size: 18px;
    }
}

/* ═══════════ PC 水平导航区 ═══════════ */
.pc-nav
{
    display: flex;
    align-items: center;
    gap: 8px;
}

.user-trigger
{
    display: flex;
    align-items: center;
    gap: 6px;
    cursor: pointer;
    padding: 4px 8px;
    border-radius: 20px;
    transition: background 0.2s;

    &:hover
    {
        background: var(--bg-page);
    }
}

.avatar
{
    background: var(--color-primary);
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
/* :deep 穿透 scoped，用于给 el-drawer 内部的元素改样式 */
.mobile-drawer :deep(.el-drawer__body)
{
    padding: 0;
}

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
    background: linear-gradient(135deg, var(--color-primary) 0%, #79bbff 100%);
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

    .el-icon
    {
        font-size: 18px;
        color: var(--text-secondary);
        flex-shrink: 0;
    }

    &.danger .el-icon
    {
        color: var(--color-danger);
    }
}
</style>
