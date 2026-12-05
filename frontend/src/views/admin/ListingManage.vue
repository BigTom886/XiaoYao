<script setup lang="ts">
// 管理后台 - 信息管理
// 表格展示全平台所有 listing（含隐藏/删除的），支持多维筛选和管理操作

import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { SearchOutlined } from '@ant-design/icons-vue'
import {
  fetchAllListings,
  hideListing,
  physicalDeleteListing,
  fetchAllCategories,
  type AdminListingQuery
} from '@/api/admin'
import type { Category, ListingSummary } from '@/api/listing'
import { confirmDialog } from '@/utils/confirm'

const router = useRouter()
const route = useRoute()

// —— 数据 ——
const listings = ref<ListingSummary[]>([])
const categories = ref<Category[]>([])
const loading = ref(false)

// —— 筛选 ——
// undefined 表示"不筛"，下拉选项用它标记"全部"
const filters = ref<AdminListingQuery>({
  type: undefined,
  categoryId: undefined,
  status: undefined,
  keyword: undefined
})

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(20)
const total = ref(0)

/**
 * 发布者 ID 筛选
 *
 * 从"用户管理"点"查看信息"跳过来时，URL 会带 ?userId=xxx；
 * 这里用字符串保存输入，再解析成合法的正整数。
 * 输入非法内容（字母、0、负数）时视为不筛选，避免请求报 400。
 */
const userIdInput = ref('')
const activeUserId = computed<number | undefined>(() =>
{
  if (!userIdInput.value) return undefined
  const n = Number(userIdInput.value)
  return Number.isInteger(n) && n > 0 ? n : undefined
})

/**
 * 表格列定义
 *
 * AntD 的 a-table 不像 Element 那样用 <el-table-column> 子组件，
 * 而是传一个 columns 数组；需要自定义单元格内容的列用 key 标记，
 * 再在 #bodyCell 插槽里根据 column.key 分发。
 */
const columns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 80 },
  { title: '类型', key: 'type', width: 80 },
  { title: '分类', key: 'category', width: 110 },
  { title: '标题', dataIndex: 'title', key: 'title', ellipsis: true },
  { title: '发布者', dataIndex: 'userId', key: 'userId', width: 90 },
  { title: '状态', key: 'status', width: 100 },
  { title: '浏览 / 收藏', key: 'heat', width: 120 },
  { title: '发布时间', key: 'createTime', width: 160 },
  // fixed: 'right' 让操作列在横向滚动时仍然可见
  { title: '操作', key: 'actions', width: 220, fixed: 'right' as const }
]

/**
 * 状态展示配置：文字 + 标签颜色
 * AntD 的 a-tag 用 color 表达语义色，没有 Element 的 type
 */
function statusInfo(status: number): { label: string; color: string }
{
  switch (status)
  {
    case 1: return { label: '正常', color: 'green' }
    case 2: return { label: '已隐藏', color: 'default' }
    case 3: return { label: '已售出', color: 'purple' }
    case 0: return { label: '已删除', color: 'red' }
    default: return { label: '未知', color: 'default' }
  }
}

/**
 * 类型展示
 */
function typeLabel(type: number): string
{
  return type === 1 ? '售卖' : type === 2 ? '求购' : '未知'
}

/**
 * 时间格式化
 */
function formatTime(t: string): string
{
  if (!t) return ''
  const d = new Date(t)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * 分页器右侧的总条数文案
 */
function totalText(totalCount: number): string
{
  return `共 ${totalCount} 条`
}

/**
 * 拉取当前页数据
 * 筛选条件里的 undefined 字段 axios 会自动跳过，不会拼进 URL
 */
async function loadListings()
{
  loading.value = true
  try
  {
    const res = await fetchAllListings({
      ...filters.value,
      userId: activeUserId.value,
      keyword: filters.value.keyword?.trim() || undefined,
      page: currentPage.value,
      size: pageSize.value
    })
    listings.value = res.data.records
    total.value = res.data.total
  }
  catch
  {
    listings.value = []
    total.value = 0
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 拉分类列表（一次即可，之后本地缓存）
 * 用 admin 版接口拿到全部含禁用的 —— 管理员可能想查禁用分类下的旧 listing
 */
async function loadCategories()
{
  try
  {
    const res = await fetchAllCategories()
    categories.value = res.data
  }
  catch { /* 拦截器已处理 */ }
}

/**
 * 应用筛选：从第 1 页重新拉数据
 */
function applyFilter()
{
  currentPage.value = 1
  loadListings()
}

/**
 * 重置筛选
 */
function resetFilter()
{
  filters.value = {
    type: undefined,
    categoryId: undefined,
    status: undefined,
    keyword: undefined
  }
  userIdInput.value = ''
  // 清掉 URL 上的 userId，否则刷新页面时 onMounted 又会把它读回来
  router.replace({ path: '/admin/listings' })
  applyFilter()
}

/**
 * 从用户管理页跳转过来时，读取 URL 上的 ?userId=xxx
 */
function initUserIdFromQuery()
{
  const raw = Array.isArray(route.query.userId)
    ? route.query.userId[0]
    : route.query.userId
  const n = Number(raw)
  if (raw && Number.isInteger(n) && n > 0)
  {
    userIdInput.value = String(n)
  }
}

/**
 * 清除"仅看某用户"的筛选
 */
function clearUserFilter()
{
  userIdInput.value = ''
  router.replace({ path: '/admin/listings' })
  applyFilter()
}

/**
 * 表格分页变化
 *
 * AntD 把分页、排序、筛选合并成一个 @change 事件，
 * 第一个参数就是分页信息。改每页条数时要顺手回到第 1 页 ——
 * 否则用户可能停在一个已经不存在的大页码上，看到一片空白
 */
function handleTableChange(pagination: { current?: number; pageSize?: number })
{
  if (pagination.pageSize && pagination.pageSize !== pageSize.value)
  {
    pageSize.value = pagination.pageSize
    currentPage.value = 1
  }
  else
  {
    currentPage.value = pagination.current ?? 1
  }
  loadListings()
}

/**
 * 查看详情：新标签页打开公开详情页，管理员保留原表格页面状态
 */
function goDetail(id: number)
{
  const url = router.resolve(`/listing/${id}`).href
  window.open(url, '_blank')
}

/**
 * 隐藏信息
 * 二次确认后调后端
 */
async function handleHide(item: ListingSummary)
{
  const confirmed = await confirmDialog(
    `确定隐藏《${item.title}》吗？隐藏后公开列表不再显示，但作者本人仍可看到。`,
    { title: '隐藏确认', okText: '确定隐藏' }
  )
  if (!confirmed) return

  try
  {
    await hideListing(item.id)
    message.success('已隐藏')
    // 本地更新状态，避免整页 reload 闪烁
    item.status = 2
  }
  catch { /* 拦截器已处理 */ }
}

/**
 * 物理删除信息（不可恢复）
 * 三重防误：确认框标题警示 + 显式文案 + 危险色按钮
 */
async function handleDelete(item: ListingSummary)
{
  const confirmed = await confirmDialog(
    `确定彻底删除《${item.title}》吗？此操作不可恢复，数据将从数据库中永久移除。`,
    { title: '危险操作', okText: '我确认删除', danger: true }
  )
  if (!confirmed) return

  try
  {
    await physicalDeleteListing(item.id)
    message.success('已删除')

    // 从当前列表移除
    listings.value = listings.value.filter(l => l.id !== item.id)
    total.value = Math.max(0, total.value - 1)

    // 若当页删空且不是第 1 页，回退一页
    if (listings.value.length === 0 && currentPage.value > 1)
    {
      currentPage.value -= 1
      await loadListings()
    }
  }
  catch { /* 拦截器已处理 */ }
}

onMounted(() =>
{
  initUserIdFromQuery()
  loadCategories()
  loadListings()
})
</script>

<template>
  <div class="listing-manage">
    <h2 class="page-title">信息管理</h2>

    <!-- —— 筛选栏 —— -->
    <div class="filter-bar">
      <!-- a-select 的 allow-clear 让用户能通过点 × 清回"全部" -->
      <a-select
        v-model:value="filters.type"
        placeholder="类型"
        allow-clear
        style="width: 120px"
      >
        <a-select-option :value="1">售卖</a-select-option>
        <a-select-option :value="2">求购</a-select-option>
      </a-select>

      <a-select
        v-model:value="filters.status"
        placeholder="状态"
        allow-clear
        style="width: 120px"
      >
        <a-select-option :value="1">正常</a-select-option>
        <a-select-option :value="3">已售出</a-select-option>
        <a-select-option :value="2">已隐藏</a-select-option>
        <a-select-option :value="0">已删除</a-select-option>
      </a-select>

      <a-select
        v-model:value="filters.categoryId"
        placeholder="分类"
        allow-clear
        style="width: 160px"
      >
        <a-select-option
          v-for="c in categories"
          :key="c.id"
          :value="c.id"
        >
          {{ c.name }}
        </a-select-option>
      </a-select>

      <a-input
        v-model:value="filters.keyword"
        placeholder="搜索标题或描述"
        allow-clear
        style="width: 240px"
        @press-enter="applyFilter"
      />

      <!-- 发布者 ID：从用户管理页跳转过来时会自动填上 -->
      <a-input
        v-model:value="userIdInput"
        placeholder="发布者 ID"
        allow-clear
        style="width: 130px"
        @press-enter="applyFilter"
      />

      <a-button type="primary" @click="applyFilter">
        <template #icon><SearchOutlined /></template>
        搜索
      </a-button>
      <a-button @click="resetFilter">重置</a-button>
    </div>

    <!-- 从用户管理跳转过来时，明确提示当前只看某个用户的信息 -->
    <div v-if="activeUserId" class="filter-context">
      <a-tag color="blue" closable @close="clearUserFilter">
        仅显示用户 #{{ activeUserId }} 的信息
      </a-tag>
    </div>

    <!-- —— 数据表格 ——
         - :data-source 传入数组（注意不叫 :data）
         - :pagination 传配置对象，内置分页器随表格一起渲染
         - #bodyCell 插槽处理需要自定义渲染的列，用 column.key 分发 -->
    <a-table
      class="table"
      :columns="columns"
      :data-source="listings"
      :loading="loading"
      :pagination="{
        current: currentPage,
        pageSize,
        total,
        showSizeChanger: true,
        pageSizeOptions: ['10', '20', '50', '100'],
        showQuickJumper: true,
        showTotal: totalText
      }"
      :row-key="(record: ListingSummary) => record.id"
      :locale="{ emptyText: '暂无数据' }"
      :scroll="{ x: 1100 }"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <!-- 类型 -->
        <template v-if="column.key === 'type'">
          <a-tag :color="record.type === 1 ? 'blue' : 'orange'">
            {{ typeLabel(record.type) }}
          </a-tag>
        </template>

        <!-- 分类 -->
        <template v-else-if="column.key === 'category'">
          {{ record.categoryName }}
        </template>

        <!-- 状态 -->
        <template v-else-if="column.key === 'status'">
          <a-tag :color="statusInfo(record.status).color">
            {{ statusInfo(record.status).label }}
          </a-tag>
        </template>

        <!-- 浏览量 / 收藏数：管理员判断"这条信息有没有人在看"的依据 -->
        <template v-else-if="column.key === 'heat'">
          <span class="time-cell">{{ record.viewCount ?? 0 }} / {{ record.favoriteCount ?? 0 }}</span>
        </template>

        <!-- 发布时间 -->
        <template v-else-if="column.key === 'createTime'">
          <span class="time-cell">{{ formatTime(record.createTime) }}</span>
        </template>

        <!-- 操作 -->
        <template v-else-if="column.key === 'actions'">
          <a-button size="small" @click="goDetail(record.id)">查看</a-button>
          <a-button
            v-if="record.status === 1 || record.status === 3"
            size="small"
            type="dashed"
            class="action-gap"
            @click="handleHide(record)"
          >
            隐藏
          </a-button>
          <a-button
            size="small"
            danger
            class="action-gap"
            @click="handleDelete(record)"
          >
            删除
          </a-button>
        </template>
      </template>
    </a-table>
  </div>
</template>

<style scoped>
.listing-manage
{
  min-height: 400px;
}

.page-title
{
  margin: 0 0 22px;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}

.filter-bar
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  padding: 16px;
  border-radius: var(--radius-lg);
  margin-bottom: 16px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  box-shadow: var(--shadow-xs);
}

.table
{
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  overflow: hidden;
  background: #fff;
}

/* 当前筛选上下文提示（如"仅显示用户 #3 的信息"） */
.filter-context
{
  margin: -4px 0 12px;
}

/* 操作列里三个按钮之间的间距（AntD 不会像 Element 那样自动加间距） */
.action-gap
{
  margin-left: 8px;
}

.time-cell
{
  color: var(--text-secondary);
  font-size: 12px;
}

@media (max-width: 767px)
{
  .filter-bar
  {
    padding: 12px;
    gap: 8px;
  }
  .filter-bar :deep(.ant-select),
  .filter-bar :deep(.ant-input)
  {
    width: 100% !important;
  }
}
</style>
