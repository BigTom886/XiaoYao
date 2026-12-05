<script setup lang="ts">
/**
 * 用户公开主页
 *
 * 存在的意义：游戏交易里"卖家靠不靠谱"是用户最关心、也最没有依据的事。
 * 看完一条信息能点进主页，看到"他还在卖什么、什么时候注册的"，
 * 是把陌生交易变成可判断交易的最低成本手段。
 *
 * 只展示公开信息：昵称、加入时间、公开信息数、在卖的东西。
 * 不含登录名和联系方式（后端接口本身就不返回）。
 */
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { UserOutlined } from '@ant-design/icons-vue'
import { fetchUserProfile, fetchUserListings, type UserProfile } from '@/api/user'
import { addFavorite, removeFavorite, type ListingSummary } from '@/api/listing'
import { useUserStore } from '@/stores/user'
import { useFavoriteStore } from '@/stores/favorite'
import ListingCard from '@/components/ListingCard.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const favoriteStore = useFavoriteStore()

const profile = ref<UserProfile | null>(null)
const listings = ref<ListingSummary[]>([])
const loading = ref(true)
const loadingMore = ref(false)
const loadFailed = ref(false)

/** 已经拿到多少条（服务端 total 是权威值，这里用来判断还有没有更多） */
const loadedCount = computed(() => listings.value.length)
const hasMore = computed(() => !!profile.value && loadedCount.value < profile.value.listingCount)

/** 头像占位：昵称首字 */
const avatarText = computed(() =>
{
  const name = profile.value?.nickname
  return name ? name.charAt(0).toUpperCase() : '?'
})

/** 加入时间：只显示到"年月"，精确到天对判断卖家新老没有额外价值 */
function joinDate(t: string | null | undefined): string
{
  if (!t) return ''
  const d = new Date(t)
  if (Number.isNaN(d.getTime())) return ''
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月`
}

async function loadProfile()
{
  loading.value = true
  loadFailed.value = false
  try
  {
    const id = Number(route.params.id)
    if (!Number.isFinite(id) || id <= 0)
    {
      loadFailed.value = true
      return
    }

    const res = await fetchUserProfile(id)
    profile.value = res.data
    listings.value = res.data.recentListings ?? []
    document.title = `${res.data.nickname} 的主页 - 逍遥 - 游戏交易集市`
  }
  catch
  {
    // 拦截器已弹提示（用户不存在时后端返回 code=404）
    profile.value = null
    loadFailed.value = true
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 加载更多
 *
 * 首屏的 recentListings 只有 8 条，从这里开始走分页接口。
 * 页码按"已加载数 / 每页数 + 1"算 —— 因为首屏那 8 条不是标准分页大小，
 * 直接 +1 会拿到重叠的数据。
 */
async function loadMore()
{
  if (!profile.value || loadingMore.value) return
  loadingMore.value = true
  try
  {
    const pageSize = 12
    const nextPage = Math.floor(loadedCount.value / pageSize) + 1
    const res = await fetchUserListings(profile.value.id, nextPage, pageSize)
    // 去重：首屏的 8 条与分页第一页的前 8 条是重叠的
    const existing = new Set(listings.value.map(l => l.id))
    listings.value = [
      ...listings.value,
      ...res.data.records.filter(l => !existing.has(l.id))
    ]
  }
  catch
  {
    // 拦截器已提示
  }
  finally
  {
    loadingMore.value = false
  }
}

function goDetail(id: number)
{
  router.push(`/listing/${id}`)
}

/**
 * 列表项：把 favorite store 的覆盖状态合并进来
 *
 * 与首页列表同一套逻辑，保证"在主页收藏完 → 换到首页心形也是实心的"。
 */
const displayListings = computed(() =>
  listings.value.map(item => ({
    ...item,
    favorited: favoriteStore.isFavorited(item.id, item.favorited)
  }))
)

/**
 * 卡片上的心形被点了一下
 *
 * 未登录 → 提示并跳登录页（带 redirect，登录后自动跳回来）
 * 已登录 → 乐观更新本地状态 + 调接口，失败回滚
 */
async function handleFavorite(id: number, next: boolean)
{
  if (!userStore.isLoggedIn)
  {
    message.info('登录后才能收藏')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }

  const target = listings.value.find(l => l.id === id)
  const prevFavorited = target?.favorited
  const prevCount = target?.favoriteCount ?? 0

  // 乐观更新
  if (target)
  {
    target.favorited = next
    target.favoriteCount = Math.max(0, prevCount + (next ? 1 : -1))
  }
  favoriteStore.setFavorited(id, next)

  try
  {
    if (next)
    {
      await addFavorite(id)
    }
    else
    {
      await removeFavorite(id)
    }
  }
  catch
  {
    // 回滚
    if (target)
    {
      target.favorited = prevFavorited
      target.favoriteCount = prevCount
    }
    favoriteStore.setFavorited(id, prevFavorited === true)
  }
}

onMounted(loadProfile)
</script>

<template>
  <div class="page">
    <main class="page-shell">
      <!-- 加载中 -->
      <div v-if="loading" class="card">
        <a-skeleton active avatar :paragraph="{ rows: 3 }" />
      </div>

      <!-- 用户不存在 -->
      <div v-else-if="loadFailed || !profile" class="card empty">
        <a-empty description="用户不存在或已被注销">
          <a-button type="primary" @click="router.push('/')">回到首页</a-button>
        </a-empty>
      </div>

      <template v-else>
        <!-- 用户信息卡 -->
        <section class="card profile">
          <a-avatar :size="64" class="avatar">
            <template v-if="profile.avatar" #default>
              <img :src="profile.avatar" alt="" />
            </template>
            <template v-else #default>{{ avatarText }}</template>
          </a-avatar>

          <div class="info">
            <h1 class="name">{{ profile.nickname }}</h1>
            <div class="meta">
              <span>加入于 {{ joinDate(profile.createTime) }}</span>
              <span class="dot">·</span>
              <span>在售 {{ profile.listingCount }} 条</span>
            </div>
          </div>
        </section>

        <!-- 他发布的信息 -->
        <section class="list-section">
          <h2 class="section-title">TA 发布的信息</h2>

          <a-empty
            v-if="listings.length === 0"
            description="TA 还没有发布过信息"
          >
            <template #image>
              <UserOutlined style="font-size: 48px; color: var(--text-placeholder)" />
            </template>
          </a-empty>

          <template v-else>
            <div class="grid">
              <ListingCard
                v-for="item in displayListings"
                :key="item.id"
                :listing="item"
                @click="goDetail"
                @favorite="handleFavorite"
              />
            </div>

            <div v-if="hasMore" class="load-more">
              <a-button :loading="loadingMore" @click="loadMore">
                加载更多
              </a-button>
            </div>
          </template>
        </section>
      </template>
    </main>
  </div>
</template>

<style scoped lang="scss">
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: 100vh;
}

.card
{
    background: var(--bg-card);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-lg);
    box-shadow: var(--shadow-sm);
    padding: 20px;
}

.empty
{
    display: flex;
    justify-content: center;
    padding: 48px 20px;
}

/* —— 用户信息卡 —— */
.profile
{
    display: flex;
    align-items: center;
    gap: 18px;
    margin-bottom: var(--gap-lg);
    padding: 24px;
    background: linear-gradient(135deg, #ffffff 0%, #f7f5ff 100%);
    border: 1px solid #ece9ff;
    border-radius: var(--radius-lg);
    box-shadow: var(--shadow-sm);
}

.avatar
{
    background: var(--gradient-brand);
    color: #fff;
    font-size: 26px;
    font-weight: 700;
    flex-shrink: 0;
    overflow: hidden;
    box-shadow: var(--shadow-glow);
}

.info
{
    min-width: 0;
}

.name
{
    margin: 0 0 6px;
    font-size: 24px;
    font-weight: 700;
    color: var(--text-primary);

    /* 昵称可能很长，单行截断 */
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.meta
{
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 13px;
    color: var(--text-secondary);
}

.dot
{
    color: var(--border-base);
}

/* —— 信息列表 —— */
.list-section
{
    margin-top: var(--gap-lg);
}

.section-title
{
    margin: 0 0 var(--gap-md);
    font-size: 16px;
    font-weight: 600;
    color: var(--text-primary);
}

.grid
{
    display: grid;
    gap: 16px;
    grid-template-columns: 1fr;

    @include tablet
    {
        grid-template-columns: repeat(2, 1fr);
    }

    @include desktop
    {
        grid-template-columns: repeat(4, 1fr);
    }
}

.load-more
{
    display: flex;
    justify-content: center;
    margin-top: var(--gap-lg);
}

@include mobile
{
    .profile
    {
        padding: 16px;
        gap: 12px;
    }

    .avatar
    {
        /* 手机上头像略小，给昵称和统计留出宽度 */
        width: 52px !important;
        height: 52px !important;
        line-height: 52px !important;
        font-size: 20px;
    }

    .name
    {
        font-size: 18px;
    }
}
</style>
