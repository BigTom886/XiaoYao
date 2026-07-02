<script setup lang="ts">
// computed：由响应式数据派生的计算值
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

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
 * 处理下拉菜单命令
 * ElDropdown 的 @command 事件会把点击项的 command 值传进来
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
 * 独立于用户菜单，避免不同权限混在一起
 */
function handlePublishCommand(command: string)
{
  if (command === 'sell')
  {
    router.push('/publish')
  }
  else if (command === 'wanted')
  {
    router.push('/publish/wanted')
  }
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
    // 用户点了取消
    return
  }

  await userStore.logout()
  ElMessage.success('已退出登录')
  router.push('/')
}
</script>

<template>
  <header class="header">
    <div class="header-inner">
      <!-- Logo：点击回首页 -->
      <h1 class="logo" @click="router.push('/')">逍遥集市</h1>

      <!-- 未登录：发布下拉 + 登录 + 注册 -->
      <!-- 发布按钮未登录也显示：让用户知道有这功能；点击后被路由守卫拦到登录页 -->
      <div v-if="!userStore.isLoggedIn" class="nav-actions">
        <el-dropdown trigger="click" @command="handlePublishCommand">
          <el-button type="primary">
            <el-icon><Plus /></el-icon>
            <span class="btn-text">发布</span>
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
        <!-- 注册按钮：加 class 便于手机端隐藏（登录页底部有注册入口） -->
        <el-button class="btn-register" @click="router.push('/register')">注册</el-button>
      </div>

      <!-- 已登录：发布下拉 + 用户下拉菜单 -->
      <div v-else class="nav-actions">
        <el-dropdown trigger="click" @command="handlePublishCommand">
          <el-button type="primary">
            <el-icon><Plus /></el-icon>
            <span class="btn-text">发布</span>
            <el-icon class="arrow"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="sell">发布售卖</el-dropdown-item>
              <el-dropdown-item command="wanted">发布求购</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <!-- ElDropdown：Element Plus 下拉菜单 -->
        <!-- trigger="click" 让点击才展开（默认是 hover，移动端体验差） -->
        <el-dropdown trigger="click" @command="handleCommand">
          <div class="user-trigger">
            <!-- el-avatar：Element Plus 头像组件 -->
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
              <!-- 只有管理员才显示后台入口 -->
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
      </div>
    </div>
  </header>
</template>

<style scoped>
.header
{
  background: #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  position: sticky;
  top: 0;
  z-index: 100;
}

.header-inner
{
  max-width: 1200px;
  margin: 0 auto;
  padding: 12px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.logo
{
  font-size: 22px;
  color: #409eff;
  cursor: pointer;
  user-select: none;
  margin: 0;
}

.nav-actions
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
}
.user-trigger:hover
{
  background: #f5f7fa;
}

.avatar
{
  background: #409eff;
  color: #fff;
  font-weight: 600;
  font-size: 14px;
}

.username
{
  color: #303133;
  font-size: 14px;
  max-width: 100px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.arrow
{
  color: #909399;
  font-size: 12px;
}

/* —— 手机端 —— */
@media (max-width: 767px)
{
  .header-inner
  {
    padding: 10px 12px;
  }
  .logo
  {
    font-size: 18px;
  }
  .nav-actions
  {
    gap: 4px;
  }
  .nav-actions :deep(.el-button)
  {
    padding: 8px 10px;
    font-size: 13px;
  }
  /* 手机上隐藏"发布信息"按钮的文字，只留图标，节省空间 */
  .btn-text
  {
    display: none;
  }
  .username
  {
    display: none;
  }
  /* 手机端隐藏"注册"按钮：登录页底部有注册入口，可以从那里进 */
  .btn-register
  {
    display: none;
  }
}
</style>
