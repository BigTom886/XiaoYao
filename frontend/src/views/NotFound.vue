<script setup lang="ts">
// useRouter：用来在代码里跳转（"返回首页"按钮）
import { useRouter } from 'vue-router'

const router = useRouter()

/**
 * 返回上一页，没历史记录时回首页
 *
 * 用户可能是从外部链接直接进来的（比如分享的失效链接），
 * 这时 history 里没有上一页，router.back() 会什么都不做 —— 按钮看起来像是坏了。
 * 所以先判断能否后退，不能就明确回首页。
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
</script>

<template>
  <div class="page">
    <div class="content">
      <!-- 404 的主视觉：大号数字 + 一句话说明 -->
      <h1 class="code">404</h1>
      <p class="title">页面不存在</p>
      <p class="desc">
        你访问的地址可能已经失效，或者从来没有存在过。<br />
        也可能是链接被复制时少了一截。
      </p>

      <div class="actions">
        <a-button type="primary" size="large" @click="router.push('/')">
          回到首页
        </a-button>
        <a-button size="large" @click="goBack">返回上一页</a-button>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: 70vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 40px 20px;
}

.content
{
    text-align: center;
    max-width: 440px;
    padding: 40px 32px;
    background: rgba(255, 255, 255, 0.72);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-xl);
    box-shadow: var(--shadow-md);
    backdrop-filter: blur(8px);
}

/* 数字做大、做渐变，让它当背景而不是主角 —— 用户真正要看的是下面那句话 */
.code
{
    margin: 0;
    font-size: 100px;
    line-height: 1;
    font-weight: 800;
    letter-spacing: 2px;
    background: var(--gradient-brand);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
    opacity: 0.9;

    @include mobile
    {
        font-size: 72px;
    }
}

.title
{
    margin: -12px 0 8px;
    font-size: 22px;
    font-weight: 600;
    color: var(--text-primary);
}

.desc
{
    margin: 0 0 28px;
    font-size: 14px;
    line-height: 1.8;
    color: var(--text-regular);
}

.actions
{
    display: flex;
    gap: 12px;
    justify-content: center;

    // 手机上两个按钮并排会挤，改成上下堆叠
    @include mobile
    {
        flex-direction: column;
        align-items: stretch;
        gap: 8px;
    }
}
</style>
