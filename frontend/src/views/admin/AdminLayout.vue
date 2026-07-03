<script setup lang="ts">
// 管理后台的整体布局：左侧导航 + 右侧内容区
// 顶部的 AppHeader 由 App.vue 统一渲染，这里不重复
//
// 结构：
//   ┌──────────── AppHeader ────────────┐
//   ├──────┬────────────────────────────┤
//   │ 侧栏 │        <router-view>       │
//   └──────┴────────────────────────────┘

import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

/**
 * 侧边栏菜单项定义
 * index：与 el-menu 的选中标识对应，同时用作跳转路径
 * icon：Element Plus 图标组件名（模板里靠 :is 动态解析）
 * label：显示文字
 */
const menuItems = [
  { index: '/admin', icon: 'DataAnalysis', label: '仪表板' },
  { index: '/admin/listings', icon: 'List', label: '信息管理' },
  { index: '/admin/categories', icon: 'Menu', label: '分类管理' }
]

/**
 * 当前激活的菜单 index
 * el-menu 用 default-active 决定哪一项高亮
 * 路由变化时通过 computed 自动同步
 */
const activeMenu = computed(() =>
{
  // 精确匹配 /admin，其余按前缀匹配（如 /admin/listings/edit/5 仍高亮 /admin/listings）
  if (route.path === '/admin') return '/admin'
  const hit = menuItems.find(m => m.index !== '/admin' && route.path.startsWith(m.index))
  return hit ? hit.index : '/admin'
})

/**
 * 点击菜单：跳转对应路由
 * el-menu 的 select 事件会把 index 作为参数传进来
 */
function handleSelect(index: string)
{
  if (index !== route.path)
  {
    router.push(index)
  }
}

// —— 响应式：小屏折叠侧栏 ——
// PC/平板：常驻宽度 200px
// 手机：折叠成 64px（只显示图标），点图标能跳转
const isMobile = ref(window.innerWidth < 768)
function onResize()
{
  isMobile.value = window.innerWidth < 768
}
onMounted(() => window.addEventListener('resize', onResize))
onUnmounted(() => window.removeEventListener('resize', onResize))
</script>

<template>
  <div class="admin-layout">
    <!-- el-menu：Element Plus 菜单组件
         - :default-active 决定高亮项
         - :collapse 控制是否折叠（只显示图标）
         - router 属性也能让 el-menu 自动跳路由，但我们用 handleSelect 手工控制，
           这样能加"点当前项不重复跳"的判断 -->
    <aside class="sidebar" :class="{ collapsed: isMobile }">
      <el-menu
        :default-active="activeMenu"
        :collapse="isMobile"
        class="menu"
        @select="handleSelect"
      >
        <el-menu-item
          v-for="item in menuItems"
          :key="item.index"
          :index="item.index"
        >
          <!-- :is 是 Vue 内置动态组件语法，根据变量值渲染对应组件
               这里根据 item.icon 字符串动态选择 Element Plus 的图标 -->
          <el-icon><component :is="item.icon" /></el-icon>
          <!-- 折叠时 el-menu 会自动隐藏 <template #title>，
               所以要用这个具名插槽包住文字，图标区域始终显示 -->
          <template #title>{{ item.label }}</template>
        </el-menu-item>
      </el-menu>
    </aside>

    <!-- 右侧主内容区：子路由渲染点 -->
    <main class="content">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.admin-layout
{
  /* min-height: 减去 AppHeader 高度（大约 64px），撑满剩余视口 */
  min-height: calc(100vh - 64px);
  display: flex;
  background: #f5f7fa;
}

.sidebar
{
  width: 200px;
  background: #fff;
  border-right: 1px solid #e6e8eb;
  /* sticky：滚动时侧栏跟随粘住，用户滚长表格时导航仍在手边
     top: 64px 让它贴在 AppHeader 底下 */
  position: sticky;
  top: 64px;
  align-self: flex-start;
  /* 让侧栏本身的高度充满可视区，方便菜单靠上排列 */
  height: calc(100vh - 64px);
  overflow-y: auto;
  transition: width 0.2s;
}
.sidebar.collapsed
{
  width: 64px;
}

.menu
{
  /* 覆盖 el-menu 默认的右边框，避免与 sidebar 的 border-right 重叠出双线 */
  border-right: none;
  height: 100%;
}

.content
{
  flex: 1;
  padding: 20px;
  /* min-width: 0 让 flex 子项能被压缩，避免长表格撑破布局 */
  min-width: 0;
}

/* —— 手机端：内容区收窄 padding —— */
@media (max-width: 767px)
{
  .content
  {
    padding: 12px;
  }
}
</style>
