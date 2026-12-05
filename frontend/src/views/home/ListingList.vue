<script setup lang="ts">
// <script setup lang="ts">：Vue 3 单文件组件的组合式 API 写法
//   - setup：编译时自动展开为 setup() 函数，无需手动 return
//   - lang="ts"：使用 TypeScript 编写脚本

// ref：把普通值包装成响应式引用，模板中会自动 .value 解包
// reactive：把整个对象变成响应式（这里我们用 ref 就够了）
// onMounted：Vue 生命周期钩子，组件挂载到 DOM 后执行一次
// onUnmounted：组件卸载前执行一次（用来清理 resize 监听）
// computed：由其他响应式数据派生的计算值
import { ref, computed, onMounted, onUnmounted } from 'vue'
// useRouter：组合式 API 里获取 router 实例（用于代码里跳转页面）
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { SearchOutlined } from '@ant-design/icons-vue'
import {
  fetchCategories,
  fetchListings,
  addFavorite,
  removeFavorite,
  type Category,
  type ListingSort,
  type ListingSummary
} from '@/api/listing'
import { useUserStore } from '@/stores/user'
import { useFavoriteStore } from '@/stores/favorite'
// 引入刚抽出的卡片子组件（<script setup> 中直接 import 就能在模板里用）
import ListingCard from '@/components/ListingCard.vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const favoriteStore = useFavoriteStore()

// —— 筛选条件（都是响应式的）——
const keyword = ref('')                 // 搜索关键词
// 用 0 作为"全部"的 sentinel（不用 null 是因为 Element Plus 2.5 的 el-radio-button
// 遇到 :value="null" 会 fallback 到 label prop，进而触发 "label act as value" 的过期警告）
const activeType = ref<number>(0)              // 0=全部, 1=售卖, 2=求购
const activeCategoryId = ref<number>(0)        // 0=全部分类, 其他=分类 id（分类 id 从 1 开始，0 不会冲突）
const activeSort = ref<ListingSort>('latest')  // 排序：latest=最新, hot=热度（按浏览量）

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(12)
const total = ref(0)

// —— 数据 ——
const categories = ref<Category[]>([])
const listings = ref<ListingSummary[]>([])
const loading = ref(false)

// —— 响应式屏幕宽度（用来给分页器切换布局）——
// window.innerWidth 只是初值；后面用 resize 监听更新
const windowWidth = ref(window.innerWidth)
function onResize()
{
  windowWidth.value = window.innerWidth
}

/**
 * 分页器的显示项
 *
 * Element 用一串 layout 字符串控制显示哪些部件，AntD 则是拆成布尔属性：
 *   - 手机 (<768px)：只留"上一页/页码/下一页"，避免溢出
 *   - 其他：另外显示总数和快速跳页
 * 依赖 windowWidth，值变化时自动重新计算
 */
const isNarrowScreen = computed(() => windowWidth.value < 768)

/**
 * 分页器右侧的总条数文案
 * a-pagination 的 show-total 接收一个函数，返回要显示的文字
 */
function totalText(totalCount: number): string
{
  return `共 ${totalCount} 条`
}

/**
 * 拉取分类列表（页面初始化时调用一次即可）
 */
async function loadCategories()
{
  try
  {
    const res = await fetchCategories()
    categories.value = res.data
  }
  catch (e)
  {
    // 拦截器已经弹过错误提示，这里不再重复
  }
}

/**
 * 拉取信息列表（根据当前筛选条件）
 */
async function loadListings()
{
  loading.value = true
  try
  {
    const res = await fetchListings({
      // 0 → undefined（axios 会自动跳过 undefined 参数，不拼进 URL）
      type: activeType.value || undefined,
      categoryId: activeCategoryId.value || undefined,
      keyword: keyword.value.trim() || undefined,
      sort: activeSort.value,
      page: currentPage.value,
      size: pageSize.value
    })
    listings.value = res.data.records
    total.value = res.data.total
  }
  catch (e)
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
 * 列表项：把 favorite store 的覆盖状态合并进来
 *
 * 为什么要合并：服务端返回的 favorited 是"拉取那一刻"的状态。
 * 在详情页收藏完再回到首页（列表被缓存或重新拉取），覆盖层保证心形状态一致。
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

  // 备份旧值，接口失败要回滚
  const target = listings.value.find(l => l.id === id)
  const prevFavorited = target?.favorited
  const prevCount = target?.favoriteCount ?? 0

  // 乐观更新：先让心形变实心，接口回来之前就有反馈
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
    // 回滚：接口失败时把界面恢复原样
    if (target)
    {
      target.favorited = prevFavorited
      target.favoriteCount = prevCount
    }
    favoriteStore.setFavorited(id, prevFavorited === true)
  }
}

/**
 * 搜索/切换条件：都从第 1 页开始
 */
function handleSearch()
{
  currentPage.value = 1
  loadListings()
}

/**
 * 切换排序：同样回到第 1 页
 *
 * 排序变了还停在第 5 页的话，新顺序的第 5 页内容跟之前完全不一样，
 * 用户会以为"数据乱了"。
 */
function handleSortChange()
{
  currentPage.value = 1
  loadListings()
}

/**
 * 分页切换
 */
function handlePageChange(p: number)
{
  currentPage.value = p
  loadListings()
  // 滚动回顶部，方便查看新的一页
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

/**
 * 点击分类快捷入口：切换分类并回到第一页
 */
function selectCategory(id: number)
{
  activeCategoryId.value = id
  handleSearch()
}

/**
 * 空结果时的一键重置：把搜索词、类型、分类、排序都恢复默认
 */
function resetFilters()
{
  keyword.value = ''
  activeType.value = 0
  activeCategoryId.value = 0
  activeSort.value = 'latest'
  handleSearch()
}

/**
 * 点击卡片跳转到详情页
 */
function goDetail(id: number)
{
  router.push(`/listing/${id}`)
}

// 组件挂载后，并行加载分类和第一页信息，同时注册 resize 监听
onMounted(() =>
{
  loadCategories()
  loadListings()
  window.addEventListener('resize', onResize)
})

// 组件卸载前记得移除监听，避免内存泄漏
onUnmounted(() =>
{
  window.removeEventListener('resize', onResize)
})
</script>

<template>
  <div class="page">
    <!-- ═══════════ Hero：品牌区 + 搜索 ═══════════ -->
    <section class="hero">
      <div class="hero-inner container">
        <div class="hero-copy">
          <span class="hero-eyebrow">手游交易 · 玩家直连</span>
          <h1 class="hero-title">
            找到你的下一件
            <span class="hero-em">神装</span>
          </h1>
          <p class="hero-sub">
            账号、装备、材料，与真实玩家直接交易 —— 发布免费，成交零佣金。
          </p>

          <!-- 搜索栏 -->
          <div class="hero-search">
            <a-input
              v-model:value="keyword"
              placeholder="搜索标题或描述，例如：宝石、账号、装备"
              allow-clear
              size="large"
              class="hero-search__input"
              @press-enter="handleSearch"
            >
              <template #prefix>
                <SearchOutlined />
              </template>
            </a-input>
            <a-button
              type="primary"
              size="large"
              class="hero-search__btn btn-gradient"
              @click="handleSearch"
            >
              搜索
            </a-button>
          </div>

          <div class="hero-badges">
            <span>免佣金</span>
            <span>直接联系卖家</span>
            <span>每日上新</span>
          </div>
        </div>

        <!-- 右侧装饰：纯 CSS，不额外请求图片 -->
        <div class="hero-art" aria-hidden="true">
          <div class="hero-art__card hero-art__card--one">
            <span class="dot" />
            <span class="line long" />
            <span class="line short" />
          </div>
          <div class="hero-art__card hero-art__card--two">
            <span class="price-tag">¥ 128</span>
            <span class="line long" />
            <span class="line short" />
          </div>
          <div class="hero-art__glow" />
        </div>
      </div>
    </section>

    <!-- ═══════════ 主体内容 ═══════════ -->
    <main class="main container">
      <!-- 语义化主标题：视觉上由 Hero 承担，这里给读屏软件和搜索引擎 -->
      <h1 class="sr-only">游戏交易集市 - 浏览售卖与求购信息</h1>

      <!-- 分类快捷入口：从 Hero 下方"浮"出来 -->
      <section class="category-strip surface" aria-label="分类筛选">
        <button
          class="chip"
          :class="{ active: activeCategoryId === 0 }"
          @click="selectCategory(0)"
        >
          全部
        </button>
        <button
          v-for="c in categories"
          :key="c.id"
          class="chip"
          :class="{ active: activeCategoryId === c.id }"
          @click="selectCategory(c.id)"
        >
          {{ c.name }}
        </button>
      </section>

      <!-- 筛选工具栏 -->
      <div class="toolbar surface">
        <div class="toolbar-group">
          <span class="toolbar-label">类型</span>
          <a-radio-group
            v-model:value="activeType"
            button-style="solid"
            class="segmented"
            @change="handleSearch"
          >
            <!-- 用 0 作为"全部" sentinel，避免 null 触发 AntD 的空值警告 -->
            <a-radio-button :value="0">全部</a-radio-button>
            <a-radio-button :value="1">售卖</a-radio-button>
            <a-radio-button :value="2">求购</a-radio-button>
          </a-radio-group>
        </div>

        <div class="toolbar-group">
          <span class="toolbar-label">排序</span>
          <a-radio-group
            v-model:value="activeSort"
            button-style="solid"
            class="segmented"
            @change="handleSortChange"
          >
            <a-radio-button value="latest">最新</a-radio-button>
            <a-radio-button value="hot">热度</a-radio-button>
          </a-radio-group>
        </div>

        <span class="result-count">
          共 <b>{{ total }}</b> 条信息
        </span>
      </div>

      <!-- 结果区 -->
      <a-spin :spinning="loading" class="results">
        <!-- 首屏骨架屏 -->
        <div v-if="loading && listings.length === 0" class="skeleton-grid">
          <div v-for="n in pageSize" :key="n" class="skeleton-card surface">
            <a-skeleton active :title="false" :paragraph="{ rows: 4 }" />
          </div>
        </div>

        <!-- 空状态 -->
        <a-empty v-else-if="!loading && listings.length === 0" description="暂无相关信息">
          <a-button type="primary" @click="resetFilters">清空筛选条件</a-button>
        </a-empty>

        <!-- 卡片网格 -->
        <div v-else class="grid grid-cols-1 grid-cols-md-2 grid-cols-lg-4">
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
            :show-total="isNarrowScreen ? undefined : totalText"
            @change="handlePageChange"
          />
        </div>
      </a-spin>
    </main>
  </div>
</template>

<style scoped lang="scss">
// @use：SCSS 现代模块导入语法（比旧的 @import 更清晰），把 responsive.scss 里的 mixin 引入本作用域
// as *：把命名空间摊平，直接写 @include mobile { }，不用写 responsive.mobile
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: 100vh;
    /* 兜底：任何子元素意外撑宽时也不让整页横向滚动。
       用 clip 而不是 hidden，避免影响详情页图片区的 sticky 定位 */
    overflow-x: clip;
}

/* ═══════════ Hero ═══════════ */
.hero
{
    position: relative;
    overflow: hidden;
    padding: 56px 0 104px;
    background: var(--gradient-hero);
    color: #fff;

    /* 两团柔光，让纯渐变不至于太平 */
    &::before,
    &::after
    {
        content: '';
        position: absolute;
        border-radius: 50%;
        pointer-events: none;
    }

    &::before
    {
        width: 520px;
        height: 520px;
        top: -220px;
        right: 6%;
        background: radial-gradient(circle, rgba(255, 255, 255, 0.22), transparent 65%);
    }

    &::after
    {
        width: 420px;
        height: 420px;
        bottom: -240px;
        left: -80px;
        background: radial-gradient(circle, rgba(6, 182, 212, 0.28), transparent 65%);
    }

    @include mobile
    {
        padding: 34px 0 84px;
    }
}

.hero-inner
{
    position: relative;
    z-index: 1;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 40px;
}

.hero-copy
{
    max-width: 620px;
}

.hero-eyebrow
{
    display: inline-flex;
    align-items: center;
    padding: 5px 14px;
    border-radius: var(--radius-pill);
    background: rgba(255, 255, 255, 0.16);
    border: 1px solid rgba(255, 255, 255, 0.22);
    font-size: 13px;
    font-weight: 500;
    letter-spacing: 0.04em;
    backdrop-filter: blur(6px);
}

.hero-title
{
    margin: 18px 0 12px;
    font-size: 46px;
    line-height: 1.15;
    font-weight: 800;
    letter-spacing: -0.02em;
}

.hero-em
{
    background: linear-gradient(90deg, #fde68a 0%, #f9a8d4 100%);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
}

.hero-sub
{
    margin: 0 0 26px;
    font-size: 16px;
    line-height: 1.7;
    color: rgba(255, 255, 255, 0.82);
}

.hero-search
{
    display: flex;
    gap: 8px;
    padding: 6px;
    background: rgba(255, 255, 255, 0.96);
    border-radius: var(--radius-pill);
    box-shadow: 0 18px 40px -18px rgba(15, 23, 42, 0.55);
    max-width: 560px;

    :deep(.ant-input-affix-wrapper)
    {
        flex: 1;
        min-width: 0;
        border: none;
        box-shadow: none;
        background: transparent;
        padding-inline: 16px;
    }

    /* 外层 wrapper 已经透明了，真正的 <input> 默认还是白底，
       会把圆角搜索条切出一个方块，这里一起去掉 */
    :deep(.ant-input)
    {
        background: transparent;
        box-shadow: none;
    }

    :deep(.ant-input-prefix)
    {
        color: var(--text-placeholder);
        margin-inline-end: 8px;
    }
}

.hero-search__btn
{
    flex-shrink: 0;
    border-radius: var(--radius-pill) !important;
    padding-inline: 26px;
}

.hero-badges
{
    display: flex;
    gap: 18px;
    margin-top: 18px;
    font-size: 13px;
    color: rgba(255, 255, 255, 0.74);

    span
    {
        display: inline-flex;
        align-items: center;
        gap: 6px;

        &::before
        {
            content: '';
            width: 6px;
            height: 6px;
            border-radius: 50%;
            background: #a5f3fc;
        }
    }
}

/* 右侧装饰卡片（纯 CSS） */
.hero-art
{
    position: relative;
    width: 320px;
    height: 230px;
    flex-shrink: 0;

    @include below-desktop
    {
        display: none;
    }
}

.hero-art__card
{
    position: absolute;
    width: 190px;
    padding: 18px;
    border-radius: 18px;
    background: rgba(255, 255, 255, 0.14);
    border: 1px solid rgba(255, 255, 255, 0.24);
    backdrop-filter: blur(12px);
    box-shadow: 0 24px 50px -24px rgba(15, 23, 42, 0.6);
    display: flex;
    flex-direction: column;
    gap: 10px;
}

.hero-art__card--one
{
    top: 10px;
    left: 0;
    transform: rotate(-6deg);
}

.hero-art__card--two
{
    bottom: 0;
    right: 0;
    transform: rotate(5deg);
}

.hero-art__card .dot
{
    width: 34px;
    height: 34px;
    border-radius: 10px;
    background: linear-gradient(135deg, #fde68a, #f9a8d4);
}

.hero-art__card .line
{
    height: 8px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.28);
}

.hero-art__card .line.long { width: 100%; }
.hero-art__card .line.short { width: 62%; }

.price-tag
{
    align-self: flex-start;
    padding: 3px 10px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.9);
    color: var(--color-primary-strong);
    font-size: 13px;
    font-weight: 700;
}

.hero-art__glow
{
    position: absolute;
    inset: 30% 10% auto;
    height: 120px;
    background: radial-gradient(circle, rgba(255, 255, 255, 0.35), transparent 70%);
    filter: blur(18px);
    z-index: -1;
}

/* ═══════════ 主体 ═══════════ */
.main
{
    padding-top: 0;
    padding-bottom: 48px;
}

/* 分类条从 Hero 底部浮上来 */
.category-strip
{
    position: relative;
    z-index: 2;
    margin-top: -52px;
    padding: 12px;
    display: flex;
    gap: 8px;
    overflow-x: auto;
    scrollbar-width: none;

    &::-webkit-scrollbar
    {
        display: none;
    }

    @include mobile
    {
        margin-top: -44px;
    }
}

.chip
{
    flex-shrink: 0;
    padding: 9px 18px;
    border: none;
    border-radius: var(--radius-pill);
    background: transparent;
    color: var(--text-regular);
    font-size: 14px;
    font-weight: 500;
    cursor: pointer;
    transition: background 0.2s, color 0.2s;

    &:hover
    {
        background: var(--color-primary-soft);
        color: var(--color-primary-strong);
    }

    &.active
    {
        background: var(--gradient-brand);
        color: #fff;
        box-shadow: var(--shadow-glow);
    }
}

/* 筛选工具栏 */
.toolbar
{
    display: flex;
    align-items: center;
    gap: 28px;
    flex-wrap: wrap;
    margin: 20px 0 24px;
    padding: 14px 20px;

    @include mobile
    {
        gap: 12px;
        padding: 12px 14px;
        margin: 14px 0 18px;
    }
}

.toolbar-group
{
    display: flex;
    align-items: center;
    gap: 10px;
}

.toolbar-label
{
    color: var(--text-secondary);
    font-size: 13px;
    flex-shrink: 0;
}

.segmented :deep(.ant-radio-button-wrapper)
{
    border: none;
    border-radius: var(--radius-pill) !important;
    background: transparent;
    color: var(--text-regular);
    box-shadow: none;
    margin-inline-end: 2px;

    &::before
    {
        display: none;
    }

    &:hover
    {
        color: var(--color-primary-strong);
        background: var(--color-primary-soft);
    }
}

.segmented :deep(.ant-radio-button-wrapper-checked)
{
    background: var(--color-primary-soft);
    color: var(--color-primary-strong);
    font-weight: 600;
    box-shadow: none;
}

.result-count
{
    margin-left: auto;
    color: var(--text-secondary);
    font-size: 13px;

    b
    {
        color: var(--text-primary);
        font-size: 16px;
        font-variant-numeric: tabular-nums;
    }

    @include mobile
    {
        margin-left: 0;
        width: 100%;
    }
}

.results
{
    display: block;
    min-height: 320px;
}

.pagination
{
    display: flex;
    justify-content: center;
    margin-top: 32px;

    @include mobile
    {
        margin-top: 20px;
    }
}

/* —— 骨架屏 —— */
.skeleton-grid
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

.skeleton-card
{
    padding: 16px;
    border-radius: var(--radius-lg);
}

/* —— Hero 手机适配 —— */
@include mobile
{
    .hero-inner
    {
        /* 手机上取消左右分栏，避免搜索框和装饰占位互相挤压 */
        display: block;
    }

    .hero-copy
    {
        max-width: 100%;
        min-width: 0;
    }

    .hero-title
    {
        font-size: 32px;
    }

    .hero-sub
    {
        font-size: 14px;
        margin-bottom: 20px;
    }

    .hero-search
    {
        max-width: 100%;
        width: 100%;
        border-radius: 18px;
        flex-wrap: nowrap;
    }

    .hero-search__btn
    {
        padding-inline: 16px;
    }

    .hero-badges
    {
        gap: 12px;
        font-size: 12px;
        flex-wrap: wrap;
    }
}
</style>
