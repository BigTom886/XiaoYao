<script setup lang="ts">
// 管理后台 - 信息管理
// 表格展示全平台所有 listing（含隐藏/删除的），支持多维筛选和管理操作

import { ref, onMounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchAllListings,
  hideListing,
  physicalDeleteListing,
  fetchAllCategories,
  type AdminListingQuery
} from '@/api/admin'
import type { Category, Listing } from '@/api/listing'

const router = useRouter()

// —— 数据 ——
const listings = ref<Listing[]>([])
const categories = ref<Category[]>([])
const loading = ref(false)

// —— 筛选 ——
// null 表示"不筛"，Element Plus 的下拉选项用它标记"全部"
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
 * 通过分类 id 反查分类名（表格内嵌显示用）
 * 用 computed 版的映射表比每次 find 更快 —— 200 条数据每渲染找一次是可以接受，
 * 但把它做成 O(1) 的 map 更严谨
 */
const categoryNameMap = computed(() =>
{
  const map = new Map<number, string>()
  for (const c of categories.value)
  {
    map.set(c.id, c.name)
  }
  return map
})

function getCategoryName(id: number): string
{
  return categoryNameMap.value.get(id) || '未分类'
}

/**
 * 状态展示配置：文字 + Element Plus tag 颜色类型
 */
function statusInfo(status: number): { label: string; type: 'success' | 'danger' | 'info' }
{
  switch (status)
  {
    case 1: return { label: '正常', type: 'success' }
    case 2: return { label: '已隐藏', type: 'info' }
    case 0: return { label: '已删除', type: 'danger' }
    default: return { label: '未知', type: 'info' }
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
  applyFilter()
}

/**
 * 分页切换
 */
function handlePageChange(p: number)
{
  currentPage.value = p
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
async function handleHide(item: Listing)
{
  try
  {
    await ElMessageBox.confirm(
      `确定隐藏《${item.title}》吗？隐藏后公开列表不再显示，但作者本人仍可看到。`,
      '隐藏确认',
      { confirmButtonText: '确定隐藏', cancelButtonText: '取消', type: 'warning' }
    )
  }
  catch { return }

  try
  {
    await hideListing(item.id)
    ElMessage.success('已隐藏')
    // 本地更新状态，避免整页 reload 闪烁
    item.status = 2
  }
  catch { /* 拦截器已处理 */ }
}

/**
 * 物理删除信息（不可恢复）
 * 三重防误：确认框标题红色警示 + 显式文案 + 危险色按钮
 */
async function handleDelete(item: Listing)
{
  try
  {
    await ElMessageBox.confirm(
      `确定彻底删除《${item.title}》吗？此操作不可恢复，数据将从数据库中永久移除。`,
      '⚠️ 危险操作',
      {
        confirmButtonText: '我确认删除',
        cancelButtonText: '取消',
        type: 'error',
        confirmButtonClass: 'el-button--danger'
      }
    )
  }
  catch { return }

  try
  {
    await physicalDeleteListing(item.id)
    ElMessage.success('已删除')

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
  loadCategories()
  loadListings()
})
</script>

<template>
  <div class="listing-manage">
    <h2 class="page-title">信息管理</h2>

    <!-- —— 筛选栏 —— -->
    <div class="filter-bar">
      <!-- el-select 的 clearable 让用户能通过点 × 清回"全部" -->
      <el-select
        v-model="filters.type"
        placeholder="类型"
        clearable
        style="width: 120px"
      >
        <el-option label="售卖" :value="1" />
        <el-option label="求购" :value="2" />
      </el-select>

      <el-select
        v-model="filters.status"
        placeholder="状态"
        clearable
        style="width: 120px"
      >
        <el-option label="正常" :value="1" />
        <el-option label="已隐藏" :value="2" />
        <el-option label="已删除" :value="0" />
      </el-select>

      <el-select
        v-model="filters.categoryId"
        placeholder="分类"
        clearable
        style="width: 160px"
      >
        <el-option
          v-for="c in categories"
          :key="c.id"
          :label="c.name"
          :value="c.id"
        />
      </el-select>

      <el-input
        v-model="filters.keyword"
        placeholder="搜索标题或描述"
        clearable
        style="width: 240px"
        @keyup.enter="applyFilter"
      />

      <el-button type="primary" @click="applyFilter">
        <el-icon><Search /></el-icon>
        搜索
      </el-button>
      <el-button @click="resetFilter">重置</el-button>
    </div>

    <!-- —— 数据表格 —— -->
    <!-- el-table：Element Plus 表格
         - stripe：斑马纹
         - v-loading：加载遮罩
         - :data 传入数组，自动按行渲染
         - 每列用 el-table-column 声明；prop 对应字段名，slot #default 可自定义单元格 -->
    <el-table
      v-loading="loading"
      :data="listings"
      stripe
      class="table"
      empty-text="暂无数据"
    >
      <el-table-column prop="id" label="ID" width="80" />

      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'primary' : 'warning'" size="small">
            {{ typeLabel(row.type) }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column label="分类" width="110">
        <template #default="{ row }">
          {{ getCategoryName(row.categoryId) }}
        </template>
      </el-table-column>

      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />

      <el-table-column prop="userId" label="发布者" width="90" />

      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusInfo(row.status).type" size="small">
            {{ statusInfo(row.status).label }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column label="发布时间" width="160">
        <template #default="{ row }">
          <span class="time-cell">{{ formatTime(row.createTime) }}</span>
        </template>
      </el-table-column>

      <!-- 操作列固定在右侧，横滚时仍可见 -->
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="goDetail(row.id)">查看</el-button>
          <el-button
            v-if="row.status === 1"
            size="small"
            type="warning"
            plain
            @click="handleHide(row)"
          >
            隐藏
          </el-button>
          <el-button
            size="small"
            type="danger"
            plain
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- —— 分页 —— -->
    <div class="pagination" v-if="total > 0">
      <el-pagination
        background
        layout="total, prev, pager, next, sizes, jumper"
        :total="total"
        :page-size="pageSize"
        :current-page="currentPage"
        :page-sizes="[10, 20, 50, 100]"
        @current-change="handlePageChange"
        @size-change="(s: number) => { pageSize = s; loadListings() }"
      />
    </div>
  </div>
</template>

<style scoped>
.listing-manage
{
  min-height: 400px;
}

.page-title
{
  margin: 0 0 20px;
  font-size: 22px;
  color: #303133;
}

.filter-bar
{
  background: #fff;
  padding: 16px;
  border-radius: 8px;
  margin-bottom: 16px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.table
{
  border-radius: 8px;
  overflow: hidden;
}

.time-cell
{
  color: #909399;
  font-size: 12px;
}

.pagination
{
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

@media (max-width: 767px)
{
  .filter-bar
  {
    padding: 12px;
    gap: 8px;
  }
  .filter-bar :deep(.el-select),
  .filter-bar :deep(.el-input)
  {
    width: 100% !important;
  }
  .pagination
  {
    justify-content: center;
  }
  .pagination :deep(.el-pagination)
  {
    flex-wrap: wrap;
  }
}
</style>
