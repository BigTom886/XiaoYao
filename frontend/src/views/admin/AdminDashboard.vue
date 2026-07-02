<script setup lang="ts">
// 占位页：待后续任务实现（管理员后台，T054+）
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<template>
  <div class="placeholder">
    <el-empty description="管理员后台开发中 (T054+)">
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
