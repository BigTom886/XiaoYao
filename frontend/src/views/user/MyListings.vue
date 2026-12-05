<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  PlusOutlined,
  DownOutlined,
  DeleteOutlined,
  EditOutlined,
  PictureOutlined,
  CheckCircleOutlined,
  UndoOutlined
} from '@ant-design/icons-vue'
import {
  fetchMyListings,
  deleteListing,
  markListingSold,
  unmarkListingSold,
  type ListingSummary
} from '@/api/listing'
import { confirmDialog } from '@/utils/confirm'

const router = useRouter()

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
 *
 * Element 用一串 layout 字符串控制显示哪些部件，AntD 则是拆成布尔属性：
 * 手机上关掉"快速跳页"，避免整行溢出
 */
const isNarrowScreen = computed(() => windowWidth.value < 768)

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
 * 跳到编辑页
 */
function goEdit(id: number)
{
  router.push(`/listing/${id}/edit`)
}

/**
 * "发布新信息"下拉：区分售卖 / 求购
 * AntD 的菜单点击抛出 { key } 对象，先解出来再判断
 */
function handlePublishCommand(info: { key: string | number })
{
  router.push(String(info.key) === 'wanted' ? '/publish/wanted' : '/publish')
}

/**
 * 状态 3 的文案：售卖信息叫"已售出"，求购信息叫"已成交"
 *
 * 后端统一用一个状态表示"这条信息已经结束"，
 * 但对着求购信息说"已售出"不通顺，所以按类型换一个词。
 */
function soldLabel(type: number): string
{
  return type === 2 ? '已成交' : '已售出'
}

/**
 * 删除信息
 * 两级防误操作：
 *   1. confirmDialog 弹二次确认
 *   2. 用户点"确定"才真正调 API
 * 删除成功后：
 *   - 从当前列表里立即摘掉，不需要整页 reload
 *   - 若删完当前页最后一条且不是第 1 页，把页码回退一页再拉数据
 */
async function handleDelete(listing: ListingSummary)
{
  const confirmed = await confirmDialog(
    `确定删除《${listing.title}》吗？删除后信息将不再对外展示。`,
    { title: '删除确认', okText: '确定删除', danger: true }
  )
  if (!confirmed) return

  try
  {
    await deleteListing(listing.id)
    message.success('已删除')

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

/**
 * 标记已售出 / 已成交
 *
 * 标记后：
 *   - 信息从公开列表消失（后端公开查询只取 status=1）
 *   - 详情页仍可通过链接访问，顶部显示"已售出"
 *   - 联系方式在详情页收起，避免买家继续问一条已经卖掉的信息
 *
 * 成功后用接口返回值覆盖本地对象，不整页 reload —— 列表滚动位置和页码都保留。
 */
async function handleMarkSold(listing: ListingSummary)
{
  const label = soldLabel(listing.type)
  const confirmed = await confirmDialog(
    `确定把《${listing.title}》标记为${label}吗？标记后会从公开列表下架，但详情页仍可通过链接访问。`,
    { title: `${label}确认`, okText: `标记${label}` }
  )
  if (!confirmed) return

  try
  {
    const res = await markListingSold(listing.id)
    Object.assign(listing, res.data)
    message.success(`已标记为${label}`)
  }
  catch
  {
    // 拦截器已弹 401/403/400 提示
  }
}

/**
 * 重新上架
 *
 * 把状态从 3 改回 1，并清空 soldTime。成功后同样只更新本地对象。
 */
async function handleUnmarkSold(listing: ListingSummary)
{
  const confirmed = await confirmDialog(
    `确定把《${listing.title}》重新上架吗？上架后会重新出现在公开列表中。`,
    { title: '重新上架', okText: '确定上架' }
  )
  if (!confirmed) return

  try
  {
    const res = await unmarkListingSold(listing.id)
    Object.assign(listing, res.data)
    message.success('已重新上架')
  }
  catch
  {
    // 拦截器已弹提示
  }
}

onMounted(() =>
{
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
    <main class="page-shell">
      <div class="page-head">
        <div>
          <!-- h1 而不是 h2：这是页面唯一的主标题。
               语义化标题层级不只看大小，更看"这一页的主题是什么" -->
          <h1 class="page-head__title">我的信息</h1>
          <p class="page-head__sub">管理你发布的售卖与求购信息</p>
        </div>
        <!-- 快捷入口：让用户在这里也能直接发布 -->
        <a-dropdown :trigger="['click']">
          <a-button type="primary" class="btn-gradient">
            <PlusOutlined />
            发布新信息
            <DownOutlined class="arrow" />
          </a-button>
          <template #overlay>
            <a-menu @click="handlePublishCommand">
              <a-menu-item key="sell">发布售卖</a-menu-item>
              <a-menu-item key="wanted">发布求购</a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </div>

      <!-- a-spin：AntD 没有 v-loading 指令，用旋转指示器包裹内容 -->
      <a-spin :spinning="loading" class="content">
        <!-- 首屏骨架屏（tasks.md T074）
             只在还没有数据时显示；翻页时用 a-spin 即可 -->
        <div v-if="loading && listings.length === 0" class="skeleton-list">
          <div v-for="n in 6" :key="n" class="skeleton-card">
            <a-skeleton active :title="false" :paragraph="{ rows: 3 }" />
          </div>
        </div>

        <!-- 空状态：没有任何数据时给个引导 -->
        <a-empty
          v-else-if="!loading && listings.length === 0"
          description="还没有发布过信息"
        >
          <a-button type="primary" @click="router.push('/publish')">立即发布</a-button>
        </a-empty>

        <!-- 卡片网格 -->
        <div v-else class="grid">
          <div
            v-for="item in listings"
            :key="item.id"
            class="card"
            :class="{ 'is-sold': item.status === 3 }"
          >
            <!-- 封面图：和首页卡片保持一致，取第一张 -->
            <div class="card-cover">
              <img
                v-if="item.images?.[0]"
                :src="item.images[0]"
                :alt="item.title"
                loading="lazy"
                class="card-cover__img"
              />
              <div v-else class="card-cover__empty">
                <PictureOutlined />
              </div>
            </div>

            <div class="card-body">
              <div class="card-tags">
                <a-tag :class="item.type === 1 ? 'tag-sell' : 'tag-want'">
                  {{ item.type === 1 ? '售卖' : '求购' }}
                </a-tag>
                <a-tag>{{ item.categoryName }}</a-tag>
                <!-- 状态徽标：正常态不显示（默认视觉即是），只标注隐藏态和已售出态 -->
                <a-tag v-if="item.status === 2" color="red">已隐藏</a-tag>
                <a-tag v-else-if="item.status === 3" color="default">
                  {{ soldLabel(item.type) }}
                </a-tag>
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

              <!-- 操作条：查看 / 编辑 / 删除
                   编辑按钮只对"正常"状态显示：
                   已隐藏(2)的信息后端不允许编辑（见 ListingService.updateMyListing），
                   放出来只会让用户点了之后看到一句报错 -->
              <div class="card-actions">
                <a-button size="small" @click="goDetail(item.id)">查看</a-button>
                <a-button
                  v-if="item.status === 1"
                  size="small"
                  @click="goEdit(item.id)"
                >
                  <template #icon><EditOutlined /></template>
                  编辑
                </a-button>
                <!-- 在售 → 可以标记售出；已售出 → 可以重新上架。
                     已隐藏(2) 两个按钮都不出现：后端不允许编辑/上架被管理员隐藏的内容 -->
                <a-button
                  v-if="item.status === 1"
                  size="small"
                  @click="handleMarkSold(item)"
                >
                  <template #icon><CheckCircleOutlined /></template>
                  标记{{ soldLabel(item.type) }}
                </a-button>
                <a-button
                  v-else-if="item.status === 3"
                  size="small"
                  @click="handleUnmarkSold(item)"
                >
                  <template #icon><UndoOutlined /></template>
                  重新上架
                </a-button>
                <a-button size="small" danger @click="handleDelete(item)">
                  <template #icon><DeleteOutlined /></template>
                  删除
                </a-button>
              </div>
            </div>
          </div>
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
.arrow
{
  margin-left: 4px;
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

.card
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: box-shadow 0.2s, transform 0.2s, border-color 0.2s;
}
.card:hover
{
  transform: translateY(-3px);
  border-color: #dcd9ff;
  box-shadow: var(--shadow-md);
}

/* —— 封面图 —— */
.card-cover
{
  width: 100%;
  /* 竖版比例，和首页卡片一致：手游截图是竖屏的，横版容器会把主体裁没 */
  aspect-ratio: 3 / 4;
  background: var(--bg-page);
  overflow: hidden;
  flex-shrink: 0;
}

.card-cover__img
{
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.card-cover__empty
{
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-placeholder);
  font-size: 28px;
}

.card-body
{
  padding: 12px 16px 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.card-tags
{
  display: flex;
  gap: 6px;
  flex-wrap: wrap;

  :deep(.ant-tag)
  {
    margin: 0;
    font-size: 11px;
    line-height: 20px;
    padding-inline: 10px;
  }
}

.card-tags :deep(.tag-sell)
{
  color: #fff;
  background: var(--gradient-brand);
}

.card-tags :deep(.tag-want)
{
  color: #fff;
  background: linear-gradient(135deg, #f59e0b, #f97316);
}

.card-title
{
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.card-title:hover
{
  color: var(--color-primary);
}

.card-desc
{
  font-size: 13px;
  color: var(--text-secondary);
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
  padding-top: 10px;
  border-top: 1px solid var(--border-lighter);
}

.price
{
  color: var(--color-danger);
  font-weight: 700;
  font-size: 18px;
}
.price-none
{
  color: var(--text-secondary);
  font-weight: 600;
  font-size: 15px;
}

.time
{
  color: var(--text-placeholder);
  font-size: 12px;
}

/* 已售出的卡片整体降一点存在感：封面去色 + 微透明，
   让"还在卖"的信息在视觉上优先被看到 */
.card.is-sold .card-cover__img
{
  filter: grayscale(0.7);
  opacity: 0.75;
}

.card-actions
{
  display: flex;
  gap: 8px;
  margin-top: auto;
  flex-wrap: wrap;
}
.card-actions :deep(.ant-btn)
{
  flex: 1;
}

.pagination
{
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

/* —— 骨架屏（加载中占位）—— */
/* 用单列堆叠：和真实卡片区（多列网格）略有差别，
   但骨架屏只在首屏出现，布局跳动的影响远小于等待时的空白感 */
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
