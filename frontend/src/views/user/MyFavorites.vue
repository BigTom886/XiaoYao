<script setup lang="ts">
/**
 * 我的收藏页
 *
 * 对应需求「浏览量和收藏功能」：
 *   - 列出当前用户收藏过的信息
 *   - 卡片直接复用 ListingCard.vue，白送一个心形按钮作为"取消收藏"入口
 *   - 取消收藏后列表实时移除，total 同步减少
 *
 * 数据来源：GET /api/listings/favorites（需登录）
 */
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { removeFavorite, addFavorite, fetchFavorites, type ListingSummary } from '@/api/listing'
import { useFavoriteStore } from '@/stores/favorite'
import ListingCard from '@/components/ListingCard.vue'

const router = useRouter()
const favoriteStore = useFavoriteStore()

// —— 数据 ——
const listings = ref<ListingSummary[]>([])
const loading = ref(false)

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(12)
const total = ref(0)

// —— 响应式：屏宽用来决定分页器显示多少部件 ——
const windowWidth = ref(window.innerWidth)
function onResize()
{
  windowWidth.value = window.innerWidth
}

/**
 * 是否是窄屏
 * 手机上关掉"快速跳页"，避免整行溢出
 */
const isNarrowScreen = computed(() => windowWidth.value < 768)

/**
 * 列表项：把 favorite store 的覆盖状态合并进来
 *
 * 为什么要合并：收藏状态是跨页面共享的。在详情页收藏完再回到这里，
 * 后端返回的数据可能还是旧的（或者这一页是缓存的），覆盖层保证界面一致。
 */
const displayListings = computed(() =>
  listings.value.map(item => ({
    ...item,
    favorited: favoriteStore.isFavorited(item.id, item.favorited)
  }))
)

/**
 * 拉取当前页数据
 */
async function loadFavorites()
{
  loading.value = true
  try
  {
    const res = await fetchFavorites(currentPage.value, pageSize.value)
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
 * 分页切换
 */
function handlePageChange(p: number)
{
  currentPage.value = p
  loadFavorites()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

/**
 * 跳到详情页
 */
function goDetail(id: number)
{
  router.push(`/listing/${id}`)
}

/**
 * 卡片上的心形被点了一下
 *
 * 这个页面里的卡片都是已收藏的，正常情况只有"取消收藏"这一个方向。
 * 但仍然按事件带过来的目标状态来判断，而不是写死"取消" ——
 * 万一 store 里的状态和后端不一致（比如同一账号在别的设备上取消了），
 * 也不会把状态点反。
 */
async function handleFavorite(id: number, next: boolean)
{
  const target = listings.value.find(l => l.id === id)
  if (!target) return

  try
  {
    if (next)
    {
      // 重新收藏：回到列表里，不移除
      await addFavorite(id)
      message.success('已收藏')
      favoriteStore.setFavorited(id, true)
      return
    }

    await removeFavorite(id)
    message.success('已取消收藏')

    // 本地移除，避免整页 loading 造成闪烁
    listings.value = listings.value.filter(l => l.id !== id)
    total.value = Math.max(0, total.value - 1)
    favoriteStore.setFavorited(id, false)

    // 若本页被清空且不是第一页，回退一页再拉
    if (listings.value.length === 0 && currentPage.value > 1)
    {
      currentPage.value -= 1
      await loadFavorites()
    }
  }
  catch
  {
    // 拦截器负责弹 401/403/400 提示；这里无需再弹
  }
}

onMounted(() =>
{
  loadFavorites()
  window.addEventListener('resize', onResize)
})

onUnmounted(() =>
{
  window.removeEventListener('resize', onResize)
})
</script>

<template>
  <div class="page">
    <main class="page-shell">
      <div class="page-head">
        <div>
          <h1 class="page-head__title">我的收藏</h1>
          <p class="page-head__sub">你收藏的宝贝都在这里</p>
        </div>
        <!-- 快捷入口：收藏多了之后需要回去对比"还在卖什么" -->
        <a-button @click="router.push('/')">去逛逛</a-button>
      </div>

      <!-- a-spin：AntD 没有 v-loading 指令，用旋转指示器包裹内容 -->
      <a-spin :spinning="loading" class="content">
        <!-- 首屏骨架屏 -->
        <div v-if="loading && listings.length === 0" class="skeleton-list">
          <div v-for="n in 6" :key="n" class="skeleton-card">
            <a-skeleton active :title="false" :paragraph="{ rows: 3 }" />
          </div>
        </div>

        <!-- 空状态：没收藏过任何东西 -->
        <a-empty
          v-else-if="!loading && listings.length === 0"
          description="还没有收藏任何信息"
        >
          <a-button type="primary" @click="router.push('/')">去逛逛</a-button>
        </a-empty>

        <!-- 卡片网格：直接复用首页的 ListingCard -->
        <div v-else class="grid">
          <ListingCard
            v-for="item in displayListings"
            :key="item.id"
            :listing="item"
            @click="goDetail"
            @favorite="handleFavorite"
          />
        </div>

        <!-- 分页 -->
        <div class="pagination" v-if="total > 0">
          <a-pagination
            :current="currentPage"
            :page-size="pageSize"
            :total="total"
            :show-size-changer="false"
            :show-quick-jumper="!isNarrowScreen"
            @change="handlePageChange"
          />
        </div>
      </a-spin>
    </main>
  </div>
</template>

<style scoped>
.page
{
  min-height: 100vh;
}

.content
{
  min-height: 300px;
  display: block;
}

.grid
{
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.pagination
{
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

/* —— 骨架屏（加载中占位）—— */
.skeleton-list
{
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.skeleton-card
{
  padding: 16px;
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  background: #fff;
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
  .grid { grid-template-columns: 1fr; }
}
</style>
