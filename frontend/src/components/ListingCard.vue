<script setup lang="ts">
// 引入 Listing 类型定义（type 关键字表示只在类型检查时引入，不产生实际运行代码）
import type { Listing } from '@/api/listing'

/**
 * defineProps：Vue 3 <script setup> 编译宏
 *   - 声明这个组件接收哪些"参数"（父组件通过属性传入的数据）
 *   - 泛型语法 defineProps<{ ... }>() 直接用 TS 类型定义 props，比 runtime 声明更简洁
 *
 * 本组件接收：
 *   - listing：一条信息数据（必填）
 *   - categoryName：分类名（选填，父组件已从 categories 表里查到）
 */
defineProps<{
  listing: Listing
  categoryName?: string
}>()

/**
 * defineEmits：<script setup> 编译宏
 *   - 声明组件对外抛出的自定义事件，父组件通过 @click 之类监听
 *   - 这里我们抛出一个 'click' 事件，携带被点击的信息 id
 */
const emit = defineEmits<{
  (e: 'click', id: number): void
}>()

/**
 * 格式化时间（YYYY-MM-DD HH:mm）
 * 单独放在组件里，让卡片可以独立使用而不依赖父组件的工具函数
 */
function formatTime(t: string): string
{
  if (!t) return ''
  const d = new Date(t)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}
</script>

<template>
  <!-- 整张卡片可点击，向父组件抛出 click 事件
       无障碍：
       - role="button" + tabindex="0"：div 默认不可交互，加这两个让屏幕阅读器识别为按钮、键盘 Tab 能到达
       - @keydown.enter / @keydown.space.prevent：模拟原生按钮的键盘触发（空格键要 prevent 否则会滚动页面）
       - aria-label：读屏软件会读这个而不是 div 里的文字堆，用一句话概括卡片内容 -->
  <div
    class="card"
    role="button"
    tabindex="0"
    :aria-label="`${listing.type === 1 ? '售卖' : '求购'}：${listing.title}${listing.price !== null ? '，价格 ' + listing.price + ' 元' : '，面议'}`"
    @click="emit('click', listing.id)"
    @keydown.enter="emit('click', listing.id)"
    @keydown.space.prevent="emit('click', listing.id)"
  >
    <!-- 类型 + 分类标签 -->
    <div class="card-tags">
      <el-tag :type="listing.type === 1 ? 'primary' : 'warning'" size="small">
        {{ listing.type === 1 ? '售卖' : '求购' }}
      </el-tag>
      <el-tag type="info" size="small">{{ categoryName || '未分类' }}</el-tag>
    </div>

    <h3 class="card-title">{{ listing.title }}</h3>
    <p class="card-desc">{{ listing.description }}</p>

    <div class="card-footer">
      <span class="price" v-if="listing.price !== null">¥ {{ listing.price }}</span>
      <span class="price price-none" v-else>面议</span>
      <span class="time">{{ formatTime(listing.createTime) }}</span>
    </div>
  </div>
</template>

<style scoped>
.card
{
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
  display: flex;
  flex-direction: column;
  gap: 8px;
  height: 100%;
}
.card:hover
{
  transform: translateY(-2px);
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.1);
}

.card-tags
{
  display: flex;
  gap: 6px;
}

.card-title
{
  font-size: 16px;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-desc
{
  font-size: 13px;
  color: #909399;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 36px;
}

.card-footer
{
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px dashed #ebeef5;
}

.price
{
  color: #f56c6c;
  font-weight: 600;
  font-size: 16px;
}
.price-none
{
  color: #909399;
  font-weight: normal;
}

.time
{
  color: #c0c4cc;
  font-size: 12px;
}

/* —— 响应式：手机端卡片更紧凑 —— */
@media (max-width: 767px)
{
  .card
  {
    padding: 12px;
    gap: 6px;
  }
  .card-title
  {
    font-size: 15px;
  }
  .card-desc
  {
    font-size: 12px;
    min-height: 32px;
  }
  .price
  {
    font-size: 15px;
  }
}
</style>
