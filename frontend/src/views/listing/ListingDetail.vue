<script setup lang="ts">
/**
 * 信息详情页
 *
 * 对应用户故事 8「信息详情与联系」：
 *   1. 从列表页点击卡片进入，展示完整描述、图片、发布者昵称、发布时间和联系方式
 *   2. 点击"联系卖家"展示联系方式，并附带复制按钮
 *   3. 点击图片打开预览器，支持滑动/点击切换图片
 *
 * 数据来源：GET /api/listings/{id}，后端返回 ListingDetailVO
 *   （已带 categoryName / userNickname，images 也已解析成数组）
 */
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { ArrowLeftOutlined, CheckCircleOutlined, CopyOutlined, EditOutlined, EyeOutlined, HeartFilled, HeartOutlined, UndoOutlined } from '@ant-design/icons-vue'
import {
  fetchListingDetail,
  recordListingView,
  addFavorite,
  removeFavorite,
  markListingSold,
  unmarkListingSold,
  type ListingDetail
} from '@/api/listing'
import { useUserStore } from '@/stores/user'
import { useFavoriteStore } from '@/stores/favorite'
import { confirmDialog } from '@/utils/confirm'
import ImagePreview from '@/components/ImagePreview.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const favoriteStore = useFavoriteStore()

// —— 状态 ——
const detail = ref<ListingDetail | null>(null)
const loading = ref(true)
const loadFailed = ref(false)

/**
 * 联系方式默认隐藏：点"联系卖家"才展示
 * 这样列表页被爬虫抓走时不会连带把联系方式一起泄露出去
 */
const contactVisible = ref(false)

/**
 * 格式化时间为 YYYY-MM-DD HH:mm
 * 与 ListingCard / MyListings 的实现保持一致
 */
function formatTime(t: string | null | undefined): string
{
  if (!t) return ''
  const d = new Date(t)
  if (Number.isNaN(d.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * 售卖 / 求购
 */
const typeName = computed(() => (detail.value?.type === 2 ? '求购' : '售卖'))

/**
 * 是否已售出 / 已成交
 *
 * 后端用 status=3 统一表示"这条信息已经结束"，
 * 售卖信息叫"已售出"，求购信息叫"已成交"。
 */
const isSold = computed(() => detail.value?.status === 3)
const soldLabel = computed(() => (detail.value?.type === 2 ? '已成交' : '已售出'))

/**
 * 头像占位文字：取昵称的第一个字
 */
const avatarText = computed(() => {
  const name = detail.value?.userNickname
  return name ? name.charAt(0).toUpperCase() : '?'
})

/**
 * 是否是"游戏账号"类信息（服务器 / 等级 / 角色名 任一有值）
 * 这三个字段只有账号类分类才会填，其它分类恒为 null
 */
const hasAccountInfo = computed(() =>
  !!detail.value && (
    !!detail.value.serverName ||
    detail.value.accountLevel !== null ||
    !!detail.value.characterName
  )
)

/**
 * 当前浏览者是不是这条信息的作者
 *
 * 作者会在页面上多看到一个"编辑"入口 —— 用户从列表点进详情、看完发现写错了，
 * 不用再绕回"我的发布"去找。
 * 游客的 user 是 null，直接短路成 false。
 */
const isOwner = computed(() =>
  !!detail.value && !!userStore.user && detail.value.userId === userStore.user.id
)

/**
 * 是否已收藏
 *
 * 三态：detail.favorited 可能是 undefined（未登录，后端不下发这个键）。
 * 用 favoriteStore 覆盖本次会话里切换过的状态，
 * 这样在详情页收藏完回到列表页，那边的卡片心形也是实心的。
 */
const isFavorited = computed(() =>
  favoriteStore.isFavorited(detail.value?.id ?? -1, detail.value?.favorited)
)

/**
 * 拉取详情
 */
async function loadDetail()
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
    const res = await fetchListingDetail(id)
    detail.value = res.data
    // 标签页标题带上信息标题（tasks.md T075）：
    // 用户往往一次开好几个详情页比价，标题都叫"信息详情"就完全分不清哪个是哪个
    if (res.data?.title)
    {
      document.title = `${res.data.title} - 逍遥 - 游戏交易集市`
    }
  }
  catch
  {
    // 拦截器已弹错误提示，这里只把页面切到"加载失败"状态
    detail.value = null
    loadFailed.value = true
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 记录一次浏览（浏览量 +1）
 *
 * 口径：**每次打开详情页都 +1** —— 不做 session 去重、不排除作者、刷新再计一次。
 *
 * 为什么用独立的 POST 接口而不是挂在详情 GET 上：
 *   GET 一旦有副作用就不再幂等。详情页有"重新加载"按钮，编辑页也要 GET 同一条信息，
 *   挂在 GET 上会让刷新、编辑甚至爬虫预取全都刷计数。
 *
 * 失败不打扰用户：这是个后台统计，失败了也无所谓（请求本身带了 silent，拦截器也不弹窗）。
 */
async function reportView()
{
  const id = Number(route.params.id)
  if (!Number.isFinite(id) || id <= 0) return
  // 已售出的信息不计数：后端 incrementViewCount 只认 status=1，
  // 这里直接跳过，避免每打开一次已售出页面就白白发一个注定 400 的请求
  if (detail.value?.status === 3) return
  try
  {
    const res = await recordListingView(id)
    // 用后端返回的最新计数覆盖，保证页面上的数字与服务端一致
    if (detail.value && Number.isFinite(res.data))
    {
      detail.value.viewCount = res.data
    }
  }
  catch
  {
    // 静默失败：浏览量只是统计指标，不该影响用户看信息
  }
}

/**
 * 收藏 / 取消收藏
 *
 * 未登录 → 提示并跳登录页（带上 redirect，登录后自动跳回来）
 * 已登录 → 乐观更新（先改本地显示，再发请求），失败回滚
 */
async function toggleFavorite()
{
  if (!detail.value) return
  // 已售出且未收藏：后端 addFavorite 会拒绝，这里提前给出明确提示
  if (isSold.value && !isFavorited.value)
  {
    message.info('该信息已售出，无法收藏')
    return
  }
  const id = detail.value.id

  if (!userStore.isLoggedIn)
  {
    message.info('登录后才能收藏')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }

  const next = !isFavorited.value
  // 备份旧值：请求失败要回滚
  const prevFavorited = detail.value.favorited
  const prevCount = detail.value.favoriteCount

  // 乐观更新：先让心形变实心，接口回来之前就有反馈
  detail.value.favorited = next
  detail.value.favoriteCount = Math.max(0, (prevCount ?? 0) + (next ? 1 : -1))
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
    // 回滚：接口失败时把界面恢复原样
    detail.value.favorited = prevFavorited
    detail.value.favoriteCount = prevCount
    favoriteStore.setFavorited(id, prevFavorited === true)
  }
}

/**
 * 标记已售出 / 已成交
 *
 * 只有作者本人能看到这个入口（模板里用 isOwner 控制）。
 * 标记成功后不需要整页重载：直接改本地 status，页面会立刻切到"已售出"形态，
 * 联系方式区块也会跟着收起。
 */
async function handleMarkSold()
{
  if (!detail.value) return
  const label = soldLabel.value
  const confirmed = await confirmDialog(
    `确定把《${detail.value.title}》标记为${label}吗？标记后会从公开列表下架，但详情页仍可通过链接访问。`,
    { title: `${label}确认`, okText: `标记${label}` }
  )
  if (!confirmed) return

  try
  {
    const res = await markListingSold(detail.value.id)
    detail.value.status = res.data.status
    detail.value.soldTime = res.data.soldTime
    detail.value.updateTime = res.data.updateTime
    message.success(`已标记为${label}`)
  }
  catch
  {
    // 拦截器已弹提示
  }
}

/**
 * 重新上架：状态回到正常，售出时间清空
 */
async function handleUnmarkSold()
{
  if (!detail.value) return
  const confirmed = await confirmDialog(
    `确定把《${detail.value.title}》重新上架吗？上架后会重新出现在公开列表中。`,
    { title: '重新上架', okText: '确定上架' }
  )
  if (!confirmed) return

  try
  {
    const res = await unmarkListingSold(detail.value.id)
    detail.value.status = res.data.status
    detail.value.soldTime = res.data.soldTime
    detail.value.updateTime = res.data.updateTime
    message.success('已重新上架')
  }
  catch
  {
    // 拦截器已弹提示
  }
}

/**
 * 复制联系方式到剪贴板
 *
 * 优先用 navigator.clipboard（需要安全上下文，localhost 满足）；
 * 在 http://局域网IP 的场景下 clipboard API 不可用，退回 execCommand 老方案。
 */
async function copyContact()
{
  const text = detail.value?.contact
  if (!text) return

  try
  {
    if (navigator.clipboard && window.isSecureContext)
    {
      await navigator.clipboard.writeText(text)
    }
    else
    {
      const textarea = document.createElement('textarea')
      textarea.value = text
      // 移到视口外但仍可被选中，否则 iOS Safari 聚焦会跳到页面上
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    message.success('联系方式已复制到剪贴板')
  }
  catch
  {
    message.error('复制失败，请手动选中后复制')
  }
}
/**
 * 返回列表页
 * 有浏览历史就后退（保留列表页的筛选条件与页码），没有就直接回首页
 */
function goBack()
{
  if (window.history.length > 1)
  {
    router.back()
  }
  else
  {
    router.push('/')
  }
}

onMounted(async () =>
{
  // 先拉详情再记浏览：反过来会出现"计数接口先返回、详情接口后返回"，
  // 导致页面上显示的浏览量比实际少 1（详情接口拿到的是自增前的值）
  await loadDetail()
  await reportView()
})

// 路由参数变化时（详情 → 详情，同一个组件实例复用，onMounted 不会再次触发）补一次计数。
// ⚠️ 这里绝不能加 immediate: true —— 那会和上面的 onMounted 叠加，首次打开就 +2。
watch(() => route.params.id, async () =>
{
  await loadDetail()
  await reportView()
})
</script>

<template>
  <div class="page">
    <main class="main container">
      <!-- 返回 / 编辑：作者本人多一个编辑入口 -->
      <div class="top-actions">
        <a-button type="text" @click="goBack">
          <template #icon><ArrowLeftOutlined /></template>
          返回
        </a-button>
        <a-button v-if="isOwner && detail!.status === 1" type="text" @click="router.push(`/listing/${detail!.id}/edit`)">
          <template #icon><EditOutlined /></template>
          编辑这条信息
        </a-button>
        <!-- 已售出的信息不能编辑（后端 updateMyListing 只接受 status=1），
             作者想改内容需要先"重新上架" -->
        <a-button
          v-if="isOwner && detail!.status === 1"
          type="text"
          @click="handleMarkSold"
        >
          <template #icon><CheckCircleOutlined /></template>
          标记{{ soldLabel }}
        </a-button>
        <a-button
          v-else-if="isOwner && detail!.status === 3"
          type="text"
          @click="handleUnmarkSold"
        >
          <template #icon><UndoOutlined /></template>
          重新上架
        </a-button>
        <!-- 收藏按钮：用 margin-left:auto 推到最右，与左侧的返回/编辑分开
             已售出且未收藏时不显示 —— 后端 addFavorite 只接受在售信息，
             放出来只会让用户点了看到一句报错；已收藏的仍可取消 -->
        <a-button
          v-if="!isSold || isFavorited"
          class="fav-btn"
          :type="isFavorited ? 'primary' : 'default'"
          :danger="isFavorited"
          @click="toggleFavorite"
        >
          <template #icon>
            <HeartFilled v-if="isFavorited" />
            <HeartOutlined v-else />
          </template>
          {{ isFavorited ? '已收藏' : '收藏' }}
        </a-button>
      </div>

      <!-- 加载中：骨架屏 -->
      <div v-if="loading" class="skeleton-wrap">
        <a-skeleton active :paragraph="{ rows: 6 }" />
      </div>

      <!-- 加载失败 / 信息不存在 -->
      <a-empty
        v-else-if="loadFailed || !detail"
        description="信息不存在、已被删除或已下架"
      >
        <a-button type="primary" @click="router.push('/')">返回首页</a-button>
        <a-button @click="loadDetail">重新加载</a-button>
      </a-empty>

      <!-- 详情主体 -->
      <div v-else class="detail">
        <!-- 左：图片 -->
        <section class="block media-block">
          <ImagePreview :images="detail.images" />
        </section>

        <!-- 右：信息 -->
        <section class="block info-block">
          <!-- 已售出提示条：比单独一个小标签更醒目，
               让从收藏夹/历史链接点进来的人第一时间知道交易已结束 -->
          <a-alert
            v-if="isSold"
            class="sold-alert"
            type="warning"
            show-icon
            :closable="false"
            :message="`该信息已${soldLabel}`"
          />

          <!-- 类型与分类
               AntD 的 a-tag 用 color 表达语义色，没有 Element 的 type -->
          <div class="tags">
            <a-tag :class="detail.type === 1 ? 'tag-sell' : 'tag-want'">
              {{ typeName }}
            </a-tag>
            <a-tag>{{ detail.categoryName }}</a-tag>
            <!-- 已售出：用状态标签而不是只靠按钮，买家一眼就能看到 -->
            <a-tag v-if="isSold" color="default">
              {{ soldLabel }}
            </a-tag>
          </div>

          <!-- 标题 -->
          <h1 class="title">{{ detail.title }}</h1>

          <!-- 价格与时间 -->
          <div class="meta-row">
            <span class="price" :class="{ 'is-sold': isSold }" v-if="detail.price !== null">¥ {{ detail.price }}</span>
            <span class="price price-none" v-else>面议</span>
            <span class="time">发布于 {{ formatTime(detail.createTime) }}</span>
            <!-- 售出时间：让后来点进来的人明确知道这条信息什么时候结束的 -->
            <span class="time" v-if="isSold && detail.soldTime">
              {{ soldLabel }} · {{ formatTime(detail.soldTime) }}
            </span>
            <!-- 浏览量与收藏数：这条信息的"热度"信号 -->
            <span class="views"><EyeOutlined /> {{ detail.viewCount ?? 0 }} 次浏览</span>
            <span class="views">{{ detail.favoriteCount ?? 0 }} 人收藏</span>
          </div>

          <!-- 账号专属信息
               注意：ant-design-vue 4.2 的 a-descriptions 还没有 items 属性
               （那是 antd 5.8 才加的），必须用 a-descriptions-item 子组件堆结构。 -->
          <a-descriptions
            v-if="hasAccountInfo"
            class="account-info"
            :column="1"
            size="small"
            bordered
          >
            <a-descriptions-item v-if="detail.serverName" label="服务器">
              {{ detail.serverName }}
            </a-descriptions-item>
            <a-descriptions-item v-if="detail.accountLevel !== null" label="账号等级">
              {{ detail.accountLevel }}
            </a-descriptions-item>
            <a-descriptions-item v-if="detail.characterName" label="角色名">
              {{ detail.characterName }}
            </a-descriptions-item>
          </a-descriptions>

          <!-- 详细描述 -->
          <h2 class="section-title">详细描述</h2>
          <!-- pre-wrap：保留用户输入的换行，同时长行自动折行 -->
          <div class="description">{{ detail.description }}</div>

          <!-- 发布者：整块可点，跳到他的公开主页
               交易场景里"这个人还卖过什么、什么时候注册的"，是判断靠不靠谱的主要依据 -->
          <h2 class="section-title">发布者</h2>
          <router-link
            :to="`/user/${detail.userId}`"
            class="publisher"
            :aria-label="`查看 ${detail.userNickname} 的主页`"
          >
            <a-avatar :size="44" class="publisher-avatar">{{ avatarText }}</a-avatar>
            <div class="publisher-info">
              <div class="publisher-name">
                {{ detail.userNickname }}
                <span class="publisher-more">查看主页</span>
              </div>
              <div class="publisher-time" v-if="detail.userCreateTime">
                注册于 {{ formatTime(detail.userCreateTime) }}
              </div>
            </div>
          </router-link>

          <!-- 联系方式 -->
          <h2 class="section-title">联系方式</h2>
          <div class="contact">
            <!-- 已售出：不再展示联系方式，避免买家继续骚扰一条已经结束的信息 -->
            <div v-if="isSold" class="sold-notice">
              该信息已{{ soldLabel }}，联系方式已隐藏
            </div>
            <template v-else-if="contactVisible">
              <span class="contact-value">{{ detail.contact }}</span>
              <a-button @click="copyContact">
                <template #icon><CopyOutlined /></template>
                复制
              </a-button>
            </template>
            <template v-else>
              <a-button type="primary" class="btn-gradient" @click="contactVisible = true">
                点击查看联系方式
              </a-button>
              <span class="contact-hint">为避免骚扰，联系方式需手动展开</span>
            </template>
          </div>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped lang="scss">
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: 100vh;
}

.main
{
    padding-top: 24px;
    padding-bottom: 48px;
}

.top-actions
{
    display: flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 16px;
    padding: 6px 8px;
    background: rgba(255, 255, 255, 0.7);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-pill);
    backdrop-filter: blur(8px);
}

/* 收藏按钮推到最右，与左侧的"返回/编辑"拉开距离 */
.fav-btn
{
    margin-left: auto;
    border-radius: var(--radius-pill);
}

/* —— 骨架屏 —— */
.skeleton-wrap
{
    background: var(--bg-card);
    border-radius: var(--radius-lg);
    padding: 24px;
    border: 1px solid var(--border-lighter);
}

/* —— 布局：PC 左右分栏，手机上下堆叠 —— */
.detail
{
    display: grid;
    grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
    gap: var(--gap-lg);
    align-items: start;
}

.block
{
    background: var(--bg-card);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-lg);
    padding: 24px;
    box-shadow: var(--shadow-sm);
}

/* 图片区在 PC 上跟随滚动，避免右侧信息很长时图片提前划走 */
.media-block
{
    @include above-mobile
    {
        position: sticky;
        top: calc(var(--header-height) + 20px);
    }
}

/* 已售出提示条：和下方的标签留一点距离 */
.sold-alert
{
    margin-bottom: 14px;
    border-radius: var(--radius-md);
}

/* —— 标签 —— */
.tags
{
    display: flex;
    gap: 6px;
    flex-wrap: wrap;

    :deep(.ant-tag)
    {
        margin: 0;
        padding: 2px 12px;
        font-size: 12px;
        line-height: 22px;
        font-weight: 500;
    }
}

.tags :deep(.tag-sell)
{
    color: #fff;
    background: var(--gradient-brand);
}

.tags :deep(.tag-want)
{
    color: #fff;
    background: linear-gradient(135deg, #f59e0b, #f97316);
}

/* —— 标题 —— */
.title
{
    margin: 14px 0 0 0;
    font-size: 28px;
    font-weight: 700;
    color: var(--text-primary);
    line-height: 1.35;
    letter-spacing: -0.01em;
    word-break: break-word;
}

/* —— 价格面板 —— */
.meta-row
{
    display: flex;
    align-items: baseline;
    gap: 16px;
    flex-wrap: wrap;
    margin-top: 18px;
    padding: 16px 18px;
    background: var(--gradient-brand-soft);
    border: 1px solid #e8e5ff;
    border-radius: var(--radius-md);
}

.price
{
    color: var(--color-danger);
    font-weight: 800;
    font-size: 32px;
    line-height: 1.1;
    letter-spacing: -0.02em;
}

.price-none
{
    color: var(--text-secondary);
    font-weight: 700;
    font-size: 24px;
}

/* 已售出：价格划掉并降色，和"仍在售"形成区分 */
.price.is-sold
{
    color: var(--text-placeholder);
    text-decoration: line-through;
}

.time
{
    color: var(--text-secondary);
    font-size: 13px;
}

/* 浏览量 / 收藏数：和"发布于"一起构成这条信息的热度信息 */
.views
{
    color: var(--text-secondary);
    font-size: 13px;
    display: inline-flex;
    align-items: center;
    gap: 4px;
}

/* —— 账号信息 —— */
.account-info
{
    margin-top: 16px;
}

/* —— 小节标题 —— */
.section-title
{
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 26px 0 12px 0;
    font-size: 15px;
    font-weight: 700;
    color: var(--text-primary);

    &::before
    {
        content: '';
        width: 4px;
        height: 16px;
        border-radius: 999px;
        background: var(--gradient-brand);
    }
}

/* —— 描述正文 —— */
.description
{
    color: var(--text-regular);
    font-size: 14px;
    line-height: 1.8;
    /* 保留用户输入的换行符，长行自动折行 */
    white-space: pre-wrap;
    word-break: break-word;
}

/* —— 发布者 —— */
.publisher
{
    display: flex;
    align-items: center;
    gap: 12px;
    /* 做成链接之后要去掉默认的下划线和颜色，保持原来的观感 */
    text-decoration: none;
    color: inherit;
    padding: 12px 14px;
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-md);
    background: var(--bg-muted);
    transition: border-color 0.15s, box-shadow 0.15s;

    &:hover
    {
        border-color: #dcd9ff;
        box-shadow: 0 6px 18px -10px rgba(99, 102, 241, 0.35);
    }
}

.publisher-avatar
{
    background: var(--gradient-brand);
    color: #fff;
    flex-shrink: 0;
}

.publisher-name
{
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 14px;
    color: var(--text-primary);
    font-weight: 500;
}

/* "查看主页"平时是淡的，悬停时变主色 —— 不抢昵称的注意力，但给出可点的暗示 */
.publisher-more
{
    font-size: 12px;
    font-weight: normal;
    color: var(--text-secondary);
    transition: color 0.15s;
}

.publisher:hover .publisher-more
{
    color: var(--color-primary);
}

.publisher-time
{
    font-size: 12px;
    color: var(--text-secondary);
    margin-top: 2px;
}

/* —— 联系方式 —— */
.contact
{
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
    padding: 16px;
    background: var(--bg-muted);
    border: 1px dashed var(--border-base);
    border-radius: var(--radius-md);
}

/* 已售出的联系方式提示：弱化但不至于看不见 */
.sold-notice
{
    padding: 10px 14px;
    border-radius: var(--radius-sm);
    background: var(--bg-page);
    color: var(--text-secondary);
    font-size: 14px;
}

.contact-value
{
    font-size: 16px;
    font-weight: 600;
    color: var(--text-primary);
    /* 联系方式是 QQ 号 / 手机号一类的长串，允许换行但不断词 */
    word-break: break-all;
}

.contact-hint
{
    font-size: 12px;
    color: var(--text-secondary);
}

/* —— 手机端：单列堆叠 —— */
@include below-desktop
{
    .detail
    {
        grid-template-columns: 1fr;
        gap: var(--gap-md);
    }
}

@include mobile
{
    .main
    {
        padding-top: 12px;
    }

    .block
    {
        padding: 16px;
        border-radius: var(--radius-md);
    }

    .title
    {
        font-size: 21px;
    }

    .price
    {
        font-size: 26px;
    }

    .meta-row
    {
        padding: 12px 14px;
        gap: 10px;
    }

    .section-title
    {
        margin-top: 20px;
    }
}
</style>
