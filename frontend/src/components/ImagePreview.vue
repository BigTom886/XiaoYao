<script setup lang="ts">
/**
 * 图片预览组件（可复用）
 *
 * 职责：
 *   - 展示一条信息的全部图片（主图 + 缩略图）
 *   - 点击任意图片打开全屏预览（灯箱），支持左右切换、键盘方向键、ESC 关闭
 *
 * 实现取舍：
 *   没有自己造轮子写灯箱，而是复用 Ant Design 的 a-image + a-image-preview-group。
 *   它已经处理好了：遮罩层、左右翻页按钮、缩放、键盘 ESC/方向键。
 *   自己重写一遍只会引入更多 bug，也不符合 DRY。
 *
 * 为什么必须用 a-image-preview-group 包起来：
 *   单张 a-image 各自预览时，灯箱里只有自己那一张，没法左右翻。
 *   放进预览组之后，组内所有图片共享同一个预览列表，点任意一张都能从头翻到尾。
 *
 * 用法：
 *   <ImagePreview :images="detail.images" />
 */
import { computed } from 'vue'
import { PictureOutlined } from '@ant-design/icons-vue'

const props = withDefaults(defineProps<{
  /** 图片 URL 数组；为空时显示占位提示 */
  images?: string[] | null
}>(), {
  images: () => []
})

/**
 * 过滤掉空串 / 空白项，避免渲染出破图
 */
const list = computed<string[]>(() =>
  (props.images ?? []).filter((src) => typeof src === 'string' && src.trim().length > 0)
)
</script>

<template>
  <div class="image-preview">
    <!-- 没有图片时的占位 -->
    <div v-if="list.length === 0" class="placeholder">
      <PictureOutlined class="placeholder-icon" />
      <span class="placeholder-text">这条信息没有上传图片</span>
    </div>

    <!-- 有图片：主图 + 缩略图，共用一个预览组 -->
    <a-image-preview-group v-else>
      <!-- 主图：点击打开灯箱。
           刻意不传 width/height —— 尺寸交给 CSS，原因见 .main-image 的注释 -->
      <a-image class="main-image" :src="list[0]" />

      <!-- 缩略图行：每张缩略图都能点开灯箱，并可从当前这张开始左右翻 -->
      <div v-if="list.length > 1" class="thumbs">
        <a-image
          v-for="(src, index) in list"
          :key="src + index"
          class="thumb"
          :src="src"
          lazy
        />
      </div>
    </a-image-preview-group>
  </div>
</template>

<style scoped lang="scss">
@use "@/assets/styles/responsive" as *;

.image-preview
{
    width: 100%;
}

/* —— 占位 —— */
.placeholder
{
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 8px;
    height: 180px;
    background: var(--bg-page);
    border: 1px dashed var(--border-base);
    border-radius: var(--radius-md);
    color: var(--text-secondary);
}

.placeholder-icon
{
    font-size: 40px;
    color: var(--text-placeholder);
}

.placeholder-text
{
    font-size: 13px;
}

/* —— 主图 —— */
/*
 * 手游截图是竖屏的（约 9:19.5），这里必须用 contain 而不是 cover：
 *   cover 会为了填满容器把上下裁掉，而截图里的角色、装备面板、聊天记录
 *   恰恰分布在画面上下 —— 裁完就只剩中间一块背景。
 * contain 会完整显示整张图，代价是两侧留白，用浅灰底填充即可，
 * 视觉上比"图被切掉一半"好得多。
 *
 * 高度不写死，用 max-height 约束：横图（比如有人传了 PC 截图）
 * 不会把页面撑爆，竖图也能完整展开。
 */
.main-image
{
    display: block;
    width: 100%;
    /* AntD 的 .ant-image 默认是 inline-block，撑不满容器，这里改成 block */
    :deep(.ant-image)
    {
        display: block;
        width: 100%;
    }

    :deep(img)
    {
        display: block;
        /* 覆盖 AntD 默认的 width:100%，否则竖图会被拉成一屏高 */
        width: auto !important;
        height: auto !important;
        max-width: 100%;
        max-height: 520px;
        margin: 0 auto;
        object-fit: contain;
        background: var(--bg-page);
        border-radius: var(--radius-md);
    }
}

/* —— 缩略图行 —— */
.thumbs
{
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(72px, 1fr));
    gap: 8px;
    margin-top: 8px;
}

.thumb
{
    width: 100%;
    border-radius: var(--radius-sm);
    overflow: hidden;
    cursor: zoom-in;
    border: 1px solid var(--border-lighter);

    /* 缩略图也按竖版比例，和主图裁剪方式保持一致，
       用户点开时不会觉得"缩略图和看到的大图不像同一张" */
    :deep(.ant-image)
    {
        display: block;
        width: 100%;
        aspect-ratio: 3 / 4;
    }

    :deep(img)
    {
        width: 100% !important;
        height: 100% !important;
        object-fit: cover;
    }
}

/* —— 手机端：主图矮一点，缩略图更密 —— */
@include mobile
{
    .main-image :deep(img)
    {
        max-height: 380px;
    }

    .thumbs
    {
        grid-template-columns: repeat(auto-fill, minmax(60px, 1fr));
        gap: 6px;
    }
}
</style>
