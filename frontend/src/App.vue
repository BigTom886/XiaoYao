<script setup lang="ts">
// useRoute：拿到当前路由信息（含 meta），用来判断是否显示导航栏
import { useRoute } from 'vue-router'
import { computed } from 'vue'
// AntD 的主题对象：defaultAlgorithm 是浅色算法，token 用来覆盖默认设计变量
import { theme as antdTheme } from 'ant-design-vue'
import AppHeader from '@/components/AppHeader.vue'

const route = useRoute()

/**
 * 是否展示导航栏
 * 登录/注册页有自己独立的排版（居中卡片、渐变背景），不需要顶部导航
 * 靠路由 meta.hideHeader 标记来控制
 */
const showHeader = computed(() => !route.meta?.hideHeader)

/**
 * 全站 AntD 主题
 *
 * 只在这里改 token，所有按钮/输入框/表格/分页会一起换风格 ——
 * 比在每个页面逐个覆盖样式可靠，也不会漏掉某个组件。
 * 页面自己的布局和装饰仍在各自的 scoped 样式里。
 */
const themeConfig = {
  algorithm: antdTheme.defaultAlgorithm,
  token: {
    // 品牌主色（靛蓝），与 theme.scss 的 --color-primary 保持一致
    colorPrimary: '#6366f1',
    colorInfo: '#6366f1',
    colorSuccess: '#10b981',
    colorWarning: '#f59e0b',
    colorError: '#ef4444',
    colorLink: '#6366f1',

    colorTextBase: '#18181b',
    colorText: '#18181b',
    colorTextSecondary: '#71717a',
    colorBgBase: '#ffffff',
    colorBgLayout: '#f6f7fb',
    colorBorder: '#e4e4e7',
    colorBorderSecondary: '#ededf2',

    // 中文字体栈：不引入网络字体（生产 CSP 只允许 self，外链字体会被拦）
    fontFamily:
      "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', 'Noto Sans', Roboto, Arial, sans-serif",
    fontSize: 14,

    // 更大的圆角，告别默认的"方正后台"观感
    borderRadius: 10,
    borderRadiusLG: 16,
    borderRadiusSM: 8,
    borderRadiusXS: 6,

    controlHeight: 38,
    controlHeightLG: 46,

    boxShadow: '0 2px 8px rgba(24, 24, 27, 0.05)',
    boxShadowSecondary: '0 12px 32px -12px rgba(24, 24, 27, 0.18)'
  },
  components: {
    Button: {
      fontWeight: 600,
      primaryShadow: '0 8px 20px -8px rgba(99, 102, 241, 0.55)',
      defaultShadow: 'none'
    },
    Card: {
      borderRadiusLG: 18
    },
    Tag: {
      borderRadiusSM: 999
    },
    Menu: {
      itemBorderRadius: 10,
      itemSelectedBg: '#eef2ff',
      itemSelectedColor: '#4f46e5',
      itemHoverBg: '#f4f4f8'
    },
    Table: {
      headerBg: '#fafafb',
      headerColor: '#3f3f46',
      borderColor: '#ededf2',
      rowHoverBg: '#fafaff'
    },
    Pagination: {
      itemActiveBg: '#6366f1'
    },
    Input: {
      activeBorderColor: '#6366f1',
      hoverBorderColor: '#a5b4fc',
      activeShadow: '0 0 0 3px rgba(99, 102, 241, 0.12)'
    },
    Select: {
      optionSelectedBg: '#eef2ff'
    },
    Modal: {
      borderRadiusLG: 20
    },
    Drawer: {
      colorBgElevated: '#ffffff'
    }
  }
}
</script>

<template>
  <!-- a-config-provider：把主题注入到所有子组件（包括弹窗、抽屉这些 teleport 到 body 的节点） -->
  <a-config-provider :theme="themeConfig">
    <AppHeader v-if="showHeader" />
    <router-view />
  </a-config-provider>
</template>

<style>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

#app {
  min-height: 100vh;
}
</style>
