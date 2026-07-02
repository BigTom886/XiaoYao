<script setup lang="ts">
// useRoute：拿到当前路由信息（含 meta），用来判断是否显示导航栏
import { useRoute } from 'vue-router'
import { computed } from 'vue'
import AppHeader from '@/components/AppHeader.vue'

const route = useRoute()

/**
 * 是否展示导航栏
 * 登录/注册页有自己独立的排版（居中卡片、渐变背景），不需要顶部导航
 * 靠路由 meta.hideHeader 标记来控制
 */
const showHeader = computed(() => !route.meta?.hideHeader)
</script>

<template>
  <AppHeader v-if="showHeader" />
  <router-view />
</template>

<style>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto,
    'Helvetica Neue', Arial, 'Noto Sans', sans-serif;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  background-color: #f5f5f5;
}
</style>
