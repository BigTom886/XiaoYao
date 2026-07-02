<script setup lang="ts">
// 占位页：待后续任务实现（T042-T044：我的信息列表 + 删除操作）
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<template>
  <div class="placeholder">
    <el-empty description="我的信息页开发中 (T042-T044)">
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
