<script setup lang="ts">
// 引入 ListingSummary 类型定义（type 关键字表示只在类型检查时引入，不产生实际运行代码）
import type { ListingSummary } from '@/api/listing'
import { EyeOutlined, HeartFilled, HeartOutlined, PictureOutlined } from '@ant-design/icons-vue'
import { computed } from 'vue'

const props = defineProps<{
  listing: ListingSummary
}>()

/**
 * defineEmits：<script setup> 编译宏
 *   - 声明组件对外抛出的自定义事件，父组件通过 @click 之类监听
 *   - 这里我们抛出 'click' 事件，携带被点击的信息 id
 *   - 以及 'favorite' 事件，携带信息 id 和**期望的新状态**
 *
 * 为什么卡片不自己调接口、不自己跳登录页：
 *   卡片是纯展示组件，"点收藏要干什么"（判断登录、调接口、乐观更新、回滚）
 *   属于业务逻辑，放在父组件里复用一次就够了 ——
 *   首页列表、用户主页、我的收藏页三处都能直接复用同一套处理。
 */
const emit = defineEmits<{
  (e: 'click', id: number): void
  (e: 'favorite', id: number, next: boolean): void
}>()

/**
 * 封面图：取第一张
 *
 * 为什么不轮流展示或做轮播：
 *   列表页的目的是"快速扫描"，一张稳定的封面比会动的图更容易比较。
 *   轮播还会让用户想点它，而整张卡片本来就是"点进详情"的入口 ——
 *   两种点击意图叠在一起反而让人犹豫。
 *
 * 只有接口返回的第一张不存在（空数组 / 空串）时才显示占位，
 * 不检查 URL 是否真的能访问 —— 那是浏览器的事，检查反而会多一次请求。
 */
const cover = computed(() => props.listing.images?.[0] ?? '')

/**
 * 是否已收藏
 *
 * 必须写 === true，不能写真值判断：
 *   后端对未登录请求**不返回 favorited 这个键**（值为 undefined），
 *   而"已登录但没收藏"返回的是 false。两者在真值判断下都是"假"，
 *   分不清就没法决定"点收藏时要不要跳登录页"。
 *
 * 这里只读 listing.favorited，不读 favorite store ——
 *   store 的覆盖层由父组件合并进 listing 后再传进来（见 ListingList.vue），
 *   组件保持无状态，避免同一份状态有两个来源。
 */
const isFavorited = computed(() => props.listing.favorited === true)

/**
 * 是否已售出 / 已成交
 *
 * 公开列表默认不返回已售出的信息，但"我的收藏"会保留它们（前端标上状态），
 * 所以卡片本身要能表达这个状态。
 */
const isSold = computed(() => props.listing.status === 3)

/**
 * 状态文案：售卖叫"已售出"，求购叫"已成交"
 */
const soldLabel = computed(() => (props.listing.type === 2 ? '已成交' : '已售出'))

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
    :aria-label="`${listing.type === 1 ? '售卖' : '求购'}：${listing.title}${isSold ? '，' + soldLabel : ''}${listing.price !== null ? '，价格 ' + listing.price + ' 元' : '，面议'}`"
    @click="emit('click', listing.id)"
    @keydown.enter="emit('click', listing.id)"
    @keydown.space.prevent="emit('click', listing.id)"
  >
    <!-- 封面图 -->
    <div class="card-cover">
      <img
        v-if="cover"
        :src="cover"
        :alt="listing.title"
        loading="lazy"
        class="card-cover__img"
        :class="{ 'is-sold': isSold }"
      />
      <!-- 没有图片时的占位：保持同样的高度，避免网格里卡片高低不齐 -->
      <div v-else class="card-cover__empty">
        <PictureOutlined />
        <span>暂无图片</span>
      </div>

      <!-- 已售出遮罩：叠在封面上，比只在正文里放一个小标签更不容易被忽略 -->
      <div v-if="isSold" class="card-cover__sold">
        <span>{{ soldLabel }}</span>
      </div>

      <!-- 类型角标叠在图上：图片成了视觉主体之后，
           把"售卖/求购"钉在左上角，比在正文里再占一行更省空间 -->
      <span
        class="card-cover__badge"
        :class="listing.type === 1 ? 'is-sell' : 'is-want'"
      >
        {{ listing.type === 1 ? '售卖' : '求购' }}
      </span>

      <!-- 收藏按钮：叠在封面右上角（左上角已被类型角标占用）
           ⚠️ @click.stop 与 @keydown.*.stop 是必须的：
             卡片根元素绑了 @click / @keydown.enter / @keydown.space，
             不阻止冒泡的话点心形会同时跳进详情页，键盘用户按回车同理。

           ⚠️ 这里**不**重复在 keydown 里 emit：
             <button> 是原生按钮，Enter/Space 会自动触发 click 事件，
             再写一遍 keydown emit 就等于切换两次（收藏 → 取消收藏 → 又收藏回来）。
             keydown 处理器只负责阻止冒泡，激活交给原生行为。 -->
      <button
        type="button"
        class="card-fav"
        :class="{ 'is-active': isFavorited }"
        :aria-label="isFavorited ? '取消收藏' : '收藏'"
        :aria-pressed="isFavorited"
        @click.stop="emit('favorite', listing.id, !isFavorited)"
        @keydown.enter.stop
        @keydown.space.stop
      >
        <HeartFilled v-if="isFavorited" />
        <HeartOutlined v-else />
      </button>
    </div>

    <div class="card-body">
      <!-- 分类标签 -->
      <div class="card-tags">
        <a-tag>{{ listing.categoryName || '未分类' }}</a-tag>
      </div>

      <h3 class="card-title">{{ listing.title }}</h3>
      <p class="card-desc">{{ listing.description }}</p>

      <div class="card-footer">
        <span class="price" v-if="listing.price !== null">¥ {{ listing.price }}</span>
        <span class="price price-none" v-else>面议</span>
        <!-- 右侧：浏览量 + 发布时间
             浏览量是"这条信息有多少人看过"的信号，和收藏数一起构成热度判断依据 -->
        <span class="card-meta">
          <span class="views" :title="`${listing.viewCount ?? 0} 次浏览`">
            <EyeOutlined /> {{ listing.viewCount ?? 0 }}
          </span>
          <span class="views" :title="`${listing.favoriteCount ?? 0} 人收藏`">
            <HeartOutlined /> {{ listing.favoriteCount ?? 0 }}
          </span>
          <span class="time">{{ formatTime(listing.createTime) }}</span>
        </span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.card
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  cursor: pointer;
  transition: transform 0.25s ease, box-shadow 0.25s ease, border-color 0.25s ease;
  display: flex;
  flex-direction: column;
  height: 100%;
  /* 图片要贴边，所以内边距交给 .card-body，这里不再留 padding */
  overflow: hidden;
  box-shadow: var(--shadow-xs);
}
.card:hover
{
  transform: translateY(-4px);
  border-color: #dcd9ff;
  box-shadow: var(--shadow-md);
}

/* —— 封面图 —— */
.card-cover
{
  position: relative;
  width: 100%;
  /*
   * 竖版比例：本项目是手游交易站，用户传的几乎都是手机截图（约 9:19.5 的竖屏）。
   * 原来用 4:3 横版时，一张竖屏截图只露出中间窄窄一条，角色、装备面板全被裁掉。
   * 3:4 仍会裁掉上下多余的部分（战斗界面、系统提示），但主体能留在画面里，
   * 同时不至于像 9:19.5 那样把卡片拉成一列细长条、一屏放不下几张。
   */
  aspect-ratio: 3 / 4;
  background: var(--bg-page);
  overflow: hidden;
  flex-shrink: 0;
}

.card-cover__img
{
  width: 100%;
  height: 100%;
  /* cover + 居中：竖图主要裁上下，保留中间的角色/装备区域 */
  object-fit: cover;
  object-position: center;
  display: block;
  transition: transform 0.3s;
}

/* 已售出：封面去色，和旁边还在卖的信息区分开 */
.card-cover__sold
{
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
  z-index: 1;
  pointer-events: none;
}

.card-cover__sold span
{
  padding: 6px 18px;
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 999px;
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 1px;
  background: rgba(0, 0, 0, 0.35);
}

.card-cover__img.is-sold
{
  filter: grayscale(0.8);
}

/* 悬停时图片轻微放大，给出"可点"的反馈 */
.card:hover .card-cover__img
{
  transform: scale(1.04);
}

.card-cover__empty
{
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--text-placeholder);
  font-size: 12px;

  /* 图标本身比文字大一号，视觉上才不会显得空 */
  :deep(.anticon)
  {
    font-size: 28px;
  }
}

.card-cover__badge
{
  position: absolute;
  top: 10px;
  left: 10px;
  /* 压在已售出遮罩(z-index:1)之上，否则角标会被那层半透明黑盖住 */
  z-index: 2;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  letter-spacing: 0.02em;
  /* 半透明黑底：无论下面是什么颜色的图，白字都读得清 */
  background: rgba(24, 24, 27, 0.55);
  backdrop-filter: blur(4px);
}

.card-cover__badge.is-sell
{
  background: var(--gradient-brand);
}

.card-cover__badge.is-want
{
  background: linear-gradient(135deg, #f59e0b 0%, #f97316 100%);
}

/* —— 收藏按钮 —— */
.card-fav
{
  position: absolute;
  top: 10px;
  right: 10px;
  /* 和类型角标一样，必须压在已售出遮罩之上才点得到、看得清 */
  z-index: 2;
  width: 32px;
  height: 32px;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  /* 毛玻璃底：和左上角类型角标同一套视觉语言，白色图标在任意底图上都读得清 */
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(6px);
  color: var(--text-regular);
  font-size: 16px;
  box-shadow: 0 2px 8px rgba(24, 24, 27, 0.12);
  transition: background 0.2s, color 0.2s, transform 0.2s;
}

.card-fav:hover
{
  background: #fff;
  color: var(--color-danger);
  transform: scale(1.08);
}

/* 键盘聚焦时给出可见的焦点圈，不能只靠 hover */
.card-fav:focus-visible
{
  outline: 2px solid var(--color-primary);
  outline-offset: 2px;
}

/* 已收藏：红色实心，一眼可辨 */
.card-fav.is-active
{
  background: var(--color-danger);
  color: #fff;
}

/* —— 正文 —— */
.card-body
{
  padding: 14px 16px 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.card-tags
{
  display: flex;
  gap: 6px;
}

.card-tags :deep(.ant-tag)
{
  margin: 0;
  padding: 1px 10px;
  font-size: 11px;
  line-height: 20px;
  color: var(--color-primary-strong);
  background: var(--color-primary-soft);
}

.card-title
{
  font-size: 15px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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

.card-footer
{
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 8px;
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--border-lighter);
}

.price
{
  color: var(--color-danger);
  font-weight: 700;
  font-size: 18px;
  line-height: 1.1;
  letter-spacing: -0.01em;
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

/* 右侧元信息：浏览量 / 收藏数 / 时间 */
.card-meta
{
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-placeholder);
  font-size: 12px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.views
{
  display: inline-flex;
  align-items: center;
  gap: 2px;
}

/* —— 响应式：手机端卡片更紧凑 —— */
@media (max-width: 767px)
{
  .card-body
  {
    padding: 10px 12px 12px;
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
