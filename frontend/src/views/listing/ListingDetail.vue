<script setup lang="ts">
// 占位页：待后续任务实现
// - T029：信息详情 API
// - T030：详情页 UI（标题/描述/图片/联系方式/发布者信息）
import { useRoute, useRouter } from 'vue-router'

// useRoute：组合式 API 里读取当前路由信息（含参数、查询字符串等）
const route = useRoute()
const router = useRouter()
</script>

<template>
  <div class="placeholder">
    <el-empty :description="`信息详情页开发中（id=${route.params.id}）`">
      <el-button type="primary" @click="router.push('/')">返回首页</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.placeholder
{
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f5f5;
}
</style>
