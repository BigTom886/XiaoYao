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
import {
  DashboardOutlined,
  UnorderedListOutlined,
  TeamOutlined,
  MenuOutlined
} from '@ant-design/icons-vue'

const route = useRoute()
const router = useRouter()

/**
 * 侧边栏菜单项定义
 * index：菜单的选中标识，同时用作跳转路径
 * icon：图标组件本身（不是字符串名）
 *
 * 为什么直接存组件而不是字符串：
 *   Element 是全局注册图标、靠 :is="'DataAnalysis'" 动态解析；
 *   AntD 的图标是按需 import 的普通组件，存组件引用最直接，
 *   也免去"注册表里没有这个名字"的运行时踩坑
 */
const menuItems = [
  { index: '/admin', icon: DashboardOutlined, label: '仪表板' },
  { index: '/admin/listings', icon: UnorderedListOutlined, label: '信息管理' },
  { index: '/admin/users', icon: TeamOutlined, label: '用户管理' },
  { index: '/admin/categories', icon: MenuOutlined, label: '分类管理' }
]

/**
 * 当前应高亮的菜单 index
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
 * AntD 的 a-menu 通过 @click 抛出 { key, keyPath, item, domEvent }
 */
function handleSelect(info: { key: string | number })
{
  const path = String(info.key)
  if (path !== route.path)
  {
    router.push(path)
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
    <!-- a-menu：Ant Design 菜单
         - :selected-keys 决定高亮项（数组形式，对应 Element 的 default-active）
         - mode="inline" 竖排
         - :inline-collapsed 折叠成只显示图标 -->
    <aside class="sidebar" :class="{ collapsed: isMobile }">
      <a-menu
        :selected-keys="[activeMenu]"
        mode="inline"
        :inline-collapsed="isMobile"
        class="menu"
        @click="handleSelect"
      >
        <a-menu-item
          v-for="item in menuItems"
          :key="item.index"
        >
          <!-- #icon 是 a-menu-item 的具名插槽：折叠时 AntD 只保留这块区域 -->
          <template #icon>
            <component :is="item.icon" />
          </template>
          <span>{{ item.label }}</span>
        </a-menu-item>
      </a-menu>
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
  /* min-height: 减去 AppHeader 高度，撑满剩余视口 */
  min-height: calc(100vh - var(--header-height));
  display: flex;
}

.sidebar
{
  width: 208px;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: saturate(180%) blur(12px);
  border-right: 1px solid var(--border-lighter);
  /* sticky：滚动时侧栏跟随粘住，用户滚长表格时导航仍在手边 */
  position: sticky;
  top: var(--header-height);
  align-self: flex-start;
  height: calc(100vh - var(--header-height));
  overflow-y: auto;
  padding: 12px 8px;
  transition: width 0.2s;
}
.sidebar.collapsed
{
  width: 64px;
  padding: 12px 4px;
}

.menu
{
  /* 覆盖 a-menu 默认的右边框，避免与 sidebar 的 border-right 重叠出双线 */
  border-inline-end: none !important;
  background: transparent;
  height: 100%;
}

.content
{
  flex: 1;
  padding: 24px;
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
