<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchMyListings,
  deleteListing,
  fetchCategories,
  type Category,
  type Listing
} from '@/api/listing'

const router = useRouter()

// —— 数据 ——
const listings = ref<Listing[]>([])
const categories = ref<Category[]>([])
const loading = ref(false)

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(12)
const total = ref(0)

// —— 响应式：屏宽用来切换分页器布局 ——
const windowWidth = ref(window.innerWidth)
function onResize()
{
  windowWidth.value = window.innerWidth
}
const paginationLayout = computed(() =>
  windowWidth.value < 768 ? 'prev, pager, next' : 'prev, pager, next, jumper, total'
)

/**
 * 通过分类 id 反查分类名
 */
function getCategoryName(id: number): string
{
  return categories.value.find(c => c.id === id)?.name || '未分类'
}

/**
 * 格式化时间为 YYYY-MM-DD HH:mm
 * 与 ListingCard 里的实现一致，独立放这避免跨组件耦合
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
 */
async function loadListings()
{
  loading.value = true
  try
  {
    const res = await fetchMyListings(currentPage.value, pageSize.value)
    listings.value = res.data.records
    total.value = res.data.total
  }
  catch
  {
    // 拦截器已弹错误提示
    listings.value = []
    total.value = 0
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 拉分类（一次即可）
 */
async function loadCategories()
{
  try
  {
    const res = await fetchCategories()
    categories.value = res.data
  }
  catch
  { /* 拦截器已处理 */ }
}

/**
 * 分页切换
 */
function handlePageChange(p: number)
{
  currentPage.value = p
  loadListings()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

/**
 * 跳到详情页查看
 */
function goDetail(id: number)
{
  router.push(`/listing/${id}`)
}

/**
 * 删除信息
 * 两级防误操作：
 *   1. ElMessageBox.confirm 弹二次确认
 *   2. 用户点"确定"才真正调 API
 * 删除成功后：
 *   - 从当前列表里立即摘掉，不需要整页 reload
 *   - 若删完当前页最后一条且不是第 1 页，把页码回退一页再拉数据
 */
async function handleDelete(listing: Listing)
{
  try
  {
    await ElMessageBox.confirm(
      `确定删除《${listing.title}》吗？删除后信息将不再对外展示。`,
      '删除确认',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning',
        // confirmButtonClass：给确认按钮加危险色，让用户三思
        confirmButtonClass: 'el-button--danger'
      }
    )
  }
  catch
  {
    // 用户点取消，ElMessageBox reject —— 静默返回
    return
  }

  try
  {
    await deleteListing(listing.id)
    ElMessage.success('已删除')

    // 本地移除，避免整页 loading 造成闪烁
    listings.value = listings.value.filter(l => l.id !== listing.id)
    total.value = Math.max(0, total.value - 1)

    // 若本页被清空且不是第一页，回退一页
    if (listings.value.length === 0 && currentPage.value > 1)
    {
      currentPage.value -= 1
      await loadListings()
    }
  }
  catch
  {
    // 拦截器负责弹 401/403/400 提示；这里无需再弹
  }
}

onMounted(() =>
{
  loadCategories()
  loadListings()
  window.addEventListener('resize', onResize)
})

onUnmounted(() =>
{
  window.removeEventListener('resize', onResize)
})
</script>

<template>
  <div class="page">
    <main class="main">
      <div class="header-row">
        <h2 class="title">我的信息</h2>
        <!-- 快捷入口：让用户在这里也能直接发布 -->
        <el-dropdown trigger="click" @command="(cmd: string) => router.push(cmd === 'sell' ? '/publish' : '/publish/wanted')">
          <el-button type="primary">
            <el-icon><Plus /></el-icon>
            发布新信息
            <el-icon class="arrow"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="sell">发布售卖</el-dropdown-item>
              <el-dropdown-item command="wanted">发布求购</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <div class="content" v-loading="loading">
        <!-- 空状态：没有任何数据时给个引导 -->
        <el-empty
          v-if="!loading && listings.length === 0"
          description="还没有发布过信息"
        >
          <el-button type="primary" @click="router.push('/publish')">立即发布</el-button>
        </el-empty>

        <!-- 卡片网格 -->
        <div v-else class="grid">
          <div
            v-for="item in listings"
            :key="item.id"
            class="card"
          >
            <div class="card-tags">
              <el-tag :type="item.type === 1 ? 'primary' : 'warning'" size="small">
                {{ item.type === 1 ? '售卖' : '求购' }}
              </el-tag>
              <el-tag type="info" size="small">{{ getCategoryName(item.categoryId) }}</el-tag>
              <!-- 状态徽标：正常态不显示（默认视觉即是），只标注隐藏态 -->
              <el-tag v-if="item.status === 2" type="danger" size="small">已隐藏</el-tag>
            </div>

            <!-- 标题可点击跳详情
                 无障碍：h3 默认不可 Tab，加 role/tabindex/keydown 让键盘可达 -->
            <h3
              class="card-title"
              role="link"
              tabindex="0"
              :aria-label="`查看详情：${item.title}`"
              @click="goDetail(item.id)"
              @keydown.enter="goDetail(item.id)"
            >
              {{ item.title }}
            </h3>
            <p class="card-desc">{{ item.description }}</p>

            <div class="card-meta">
              <span class="price" v-if="item.price !== null">¥ {{ item.price }}</span>
              <span class="price price-none" v-else>面议</span>
              <span class="time">{{ formatTime(item.createTime) }}</span>
            </div>

            <!-- 操作条：查看 / 删除 -->
            <div class="card-actions">
              <el-button size="small" @click="goDetail(item.id)">查看</el-button>
              <el-button size="small" type="danger" plain @click="handleDelete(item)">
                <el-icon><Delete /></el-icon>
                删除
              </el-button>
            </div>
          </div>
        </div>

        <!-- 分页 -->
        <div class="pagination" v-if="total > 0">
          <el-pagination
            background
            :layout="paginationLayout"
            :total="total"
            :page-size="pageSize"
            :current-page="currentPage"
            @current-change="handlePageChange"
          />
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
.page
{
  min-height: 100vh;
  background: #f5f5f5;
}
.main
{
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px;
}

.header-row
{
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}
.title
{
  margin: 0;
  font-size: 22px;
  color: #303133;
}
.arrow
{
  margin-left: 4px;
}

.content
{
  min-height: 300px;
}

.grid
{
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.card
{
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition: box-shadow 0.2s;
}
.card:hover
{
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
}

.card-tags
{
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.card-title
{
  font-size: 16px;
  color: #303133;
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.card-title:hover
{
  color: #409eff;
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

.card-meta
{
  display: flex;
  justify-content: space-between;
  align-items: center;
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

.card-actions
{
  display: flex;
  gap: 8px;
  margin-top: auto;
}
.card-actions :deep(.el-button)
{
  flex: 1;
}

.pagination
{
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

/* —— 响应式 —— */
@media (max-width: 1279px)
{
  .grid { grid-template-columns: repeat(3, 1fr); }
}
@media (max-width: 1023px)
{
  .grid { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 767px)
{
  .main { padding: 12px; }
  .title { font-size: 18px; }
  .grid { grid-template-columns: 1fr; }
  .card { padding: 12px; }
}
</style>
