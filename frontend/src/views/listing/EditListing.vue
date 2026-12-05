<script setup lang="ts">
/**
 * 编辑信息页
 *
 * 复用 ListingForm：create 和 edit 的字段、校验规则、图片逻辑完全一样，
 * 只有"提交时调哪个接口"不同，没必要维护两份表单。
 *
 * 权限判断放两层：
 *   1. 这里先按详情里的 userId 拦一道，非作者直接给提示页（不用等后端 403）
 *   2. 后端 updateMyListing 里还会再校验一次 —— 前端拦的是体验，后端拦的是安全
 */
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchListingDetail, type ListingDetail } from '@/api/listing'
import { useUserStore } from '@/stores/user'
import ListingForm from '@/components/ListingForm.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const detail = ref<ListingDetail | null>(null)
const loading = ref(true)
/** 加载失败或没有权限时的提示语；空串表示一切正常 */
const blockedReason = ref('')

/**
 * 传给 ListingForm 的初始值
 *
 * 详情接口在"已售出"时会返回 contact=null，但已售出的信息在上面的
 * loadDetail 里已经被拦掉了，走不到表单；这里再兜一层空串，
 * 让表单的 contact 类型始终是 string。
 */
const formInitial = computed(() =>
  detail.value ? { ...detail.value, contact: detail.value.contact ?? '' } : null
)

async function loadDetail()
{
  loading.value = true
  blockedReason.value = ''
  try
  {
    const id = Number(route.params.id)
    if (!Number.isFinite(id) || id <= 0)
    {
      blockedReason.value = '信息不存在或已被删除'
      return
    }

    const res = await fetchListingDetail(id)
    const data = res.data

    // 详情接口本身已经过滤掉已删除/已隐藏的内容，能走到这里说明它是可见的。
    // 但"可见"不等于"可编辑"：作者才允许改
    if (userStore.user && data.userId !== userStore.user.id)
    {
      blockedReason.value = '只能编辑自己发布的信息'
      return
    }

    // 已售出的信息后端不允许编辑（updateMyListing 只接受 status=1）。
    // 在这里提前拦住，免得用户填完整个表单点保存才看到报错。
    if (data.status !== 1)
    {
      blockedReason.value = data.status === 3
        ? '该信息已售出，请先回到“我的信息”重新上架后再编辑'
        : '该信息当前不可编辑'
      return
    }

    detail.value = data
    document.title = `编辑：${data.title} - 逍遥 - 游戏交易集市`
  }
  catch
  {
    // 拦截器已弹提示（比如 404 会返回 code=404）
    detail.value = null
    blockedReason.value = '信息不存在、已被删除或已下架'
  }
  finally
  {
    loading.value = false
  }
}

onMounted(loadDetail)
</script>

<template>
  <div class="page">
    <!-- 加载中：骨架屏，和详情页保持一致的观感 -->
    <div v-if="loading" class="container skeleton-wrap">
      <a-skeleton active :paragraph="{ rows: 8 }" />
    </div>

    <!-- 无权编辑 / 信息不存在 -->
    <div v-else-if="blockedReason || !detail" class="container empty-wrap">
      <a-empty :description="blockedReason || '信息不存在'">
        <a-button type="primary" @click="router.push('/my')">返回我的发布</a-button>
        <a-button @click="router.push('/')">回到首页</a-button>
      </a-empty>
    </div>

    <!-- 编辑表单 -->
    <ListingForm
      v-else
      mode="edit"
      :listing-id="detail.id"
      :type="detail.type"
      :initial="formInitial"
      title="编辑信息"
      submit-text="保存修改"
    />
  </div>
</template>

<style scoped lang="scss">
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: calc(100vh - var(--header-height));
    padding: 32px 0 48px;

    @include mobile
    {
        padding: 16px 0;
    }
}

.skeleton-wrap
{
    max-width: 860px;
    background: var(--bg-card);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-lg);
    padding: 32px;
    box-shadow: var(--shadow-sm);
}

.empty-wrap
{
    max-width: 860px;
    background: var(--bg-card);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-lg);
    padding: 48px 32px;
    box-shadow: var(--shadow-sm);
    display: flex;
    justify-content: center;
}
</style>
