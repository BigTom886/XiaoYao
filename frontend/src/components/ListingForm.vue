<script setup lang="ts">
/**
 * 信息发布通用表单
 *
 * 一个组件覆盖两种发布场景：
 *   - 售卖（type=1）：Publish.vue 传入
 *   - 求购（type=2）：CreateWanted.vue 传入
 *
 * 组件不包含"类型选择"控件 —— type 由父页面通过 prop 锁定，
 * 用户在求购页不会看到"售卖"按钮，反之亦然。
 *
 * 提交流程：
 *   1) 前端表单校验
 *   2) POST /api/listings（含 type）→ 拿到 id
 *   3) 若选了图片：POST /api/listings/{id}/images
 *   4) 跳转 /listing/{id}
 */
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { CloseOutlined } from '@ant-design/icons-vue'
import ImageUploader from '@/components/ImageUploader.vue'
import {
  fetchCategories,
  createListing,
  updateListing,
  uploadImages,
  type Category,
  type CreateListingPayload
} from '@/api/listing'

/* ============ Props ============ */

// withDefaults + 泛型 defineProps：type 必填，其他都是可选带默认值
const props = withDefaults(defineProps<{
  /** 信息类型：1-售卖, 2-求购。由父页面锁定，用户无法在页面内修改 */
  type: number
  /** 页面标题 */
  title?: string
  /** 描述字段的占位符，两种场景措辞不同 */
  descriptionPlaceholder?: string
  /** 价格字段的标签，售卖叫"价格"、求购叫"预算" */
  priceLabel?: string
  /** 价格字段的辅助提示 */
  priceHint?: string
  /** 提交按钮文案 */
  submitText?: string
  /** 表单模式：create 走发布接口，edit 走编辑接口 */
  mode?: 'create' | 'edit'
  /** 编辑模式下的目标信息 ID（mode === 'edit' 时必填） */
  listingId?: number | null
  /**
   * 编辑模式下的初始值；null 表示新建
   *
   * 只声明表单真正用得上的字段，不直接依赖 ListingDetail：
   * TypeScript 是结构化的，传一个详情对象进来天然兼容，
   * 而表单也不会因为详情 VO 以后加了字段就被迫跟着变。
   */
  initial?: {
    categoryId: number
    title: string
    description: string
    price: number | null
    contact: string
    serverName: string | null
    accountLevel: number | null
    characterName: string | null
    images: string[]
  } | null
}>(), {
  title: '发布信息',
  descriptionPlaceholder: '尽可能详细地描述你要发布的内容',
  priceLabel: '价格',
  priceHint: '元；留空 = 面议',
  submitText: '立即发布',
  mode: 'create',
  listingId: null,
  initial: null
})

const router = useRouter()

const isEdit = computed(() => props.mode === 'edit')

/* ============ 分类数据 ============ */

const categories = ref<Category[]>([])

// 账号类分类：靠名字里含"账号"识别
const isAccountCategory = computed(() =>
{
  const c = categories.value.find(x => x.id === form.categoryId)
  return !!c && c.name.includes('账号')
})

/* ============ 表单数据 ============ */

// 注意：不再包含 type 字段（由 props 提供），提交时统一拼进 payload
const form = reactive({
  categoryId: props.initial?.categoryId ?? 0,
  title: props.initial?.title ?? '',
  description: props.initial?.description ?? '',
  price: props.initial?.price ?? null as number | null,
  contact: props.initial?.contact ?? '',
  serverName: props.initial?.serverName ?? null as string | null,
  accountLevel: props.initial?.accountLevel ?? null as number | null,
  characterName: props.initial?.characterName ?? null as string | null
})

/**
 * 编辑模式下保留的既有图片（URL 列表）
 *
 * 这些图已经在服务器上了，不需要再传一次 ——
 * 用户能做的只是"删掉某一张"。新增的图走 imageList（本地 File[]）。
 * 提交顺序：先 PUT 带上保留的 URL，再调上传接口追加新图。
 */
const keptImages = ref<string[]>(props.initial?.images ?? [])

/** 删掉一张已上传的图片（只是从待提交列表里移除，服务器上的文件不删） */
function removeKeptImage(url: string)
{
  keptImages.value = keptImages.value.filter(u => u !== url)
}

const imageList = ref<File[]>([])
const MAX_IMAGES = 5

/**
 * 还能再选几张新图
 *
 * 上限是"总数"而不是"新增数"：
 *   已有 4 张时，最多还能再加 1 张。
 *   传给 ImageUploader 之后，它的"+"按钮会在到达上限时自动隐藏。
 */
const remainingSlots = computed(() =>
  Math.max(0, MAX_IMAGES - keptImages.value.length)
)

/* ============ 校验规则 ============ */

/**
 * AntD（async-validator）的规则数组
 *
 * 与 Element 的两处差异要留意：
 *   1. 没有 trigger 字段 —— 触发时机由 Form.Item 的 validate-trigger 决定
 *   2. 自定义校验器返回 Promise，失败时 reject(new Error(提示语))，
 *      而不是调 callback —— 少一层缩进，读起来就是普通的 if/return
 */
const rules = {
  categoryId: [
    {
      validator: (_rule: unknown, value: number) =>
        value && value > 0
          ? Promise.resolve()
          : Promise.reject(new Error('请选择分类'))
    }
  ],
  title: [
    { required: true, message: '请输入标题' },
    { min: 2, max: 50, message: '标题长度 2-50 个字符' }
  ],
  description: [
    { required: true, message: '请输入详细描述' },
    { min: 5, max: 2000, message: '描述长度 5-2000 个字符' }
  ],
  contact: [
    { required: true, message: '请填写联系方式' },
    { min: 2, max: 100, message: '联系方式长度 2-100 个字符' },
    // 与后端 @ValidContact 的白名单对齐（tasks.md T077）：
    // 后端只接受中英文、数字和 - _ + @ . : / 空格。
    // 前端先拦一道，用户能当场看到是哪几个字符不行，
    // 而不是填完点提交、被后端丢回一句"联系方式格式不正确"
    {
      pattern: /^[一-龥a-zA-Z0-9\-_@.:/+ ]+$/,
      message: '只能包含中英文、数字和 - _ + @ . : / 空格'
    }
  ],
  // 价格：范围和后端 @DecimalMin(0) / @Digits(10,2) 一致。
  // a-input-number 已经限制了 min=0，这里再声明一次是为了
  // 用户手动输入时能立刻看到红字，而不是输入框默默把值改掉
  price: [
    {
      validator: (_rule: unknown, value: number | null) =>
      {
        if (value === null || value === undefined) return Promise.resolve()   // 留空 = 面议，合法
        if (Number(value) < 0) return Promise.reject(new Error('价格不能为负数'))
        if (Number(value) > 9999999999) return Promise.reject(new Error('价格数值过大'))
        return Promise.resolve()
      }
    }
  ],
  serverName: [
    { max: 50, message: '服务器名最多 50 个字符' }
  ],
  accountLevel: [
    {
      validator: (_rule: unknown, value: number | null) =>
      {
        if (value === null || value === undefined) return Promise.resolve()   // 账号字段都是选填
        if (value < 1 || value > 999) return Promise.reject(new Error('账号等级需在 1-999 之间'))
        return Promise.resolve()
      }
    }
  ],
  characterName: [
    { max: 50, message: '角色名最多 50 个字符' }
  ]
}

/* ============ 提交 ============ */

const formRef = ref<FormInstance>()
const submitting = ref(false)

/**
 * 提交失败时的错误信息（tasks.md T072）
 *
 * 为什么不能只靠 message 弹一下就完事：
 *   那个提示 3 秒后就消失了。用户如果刚好在低头看手机，等他抬头，
 *   屏幕上什么都没有 —— 点了"发布"却毫无反应，只能再点一次。
 *   把错误留在表单里，用户能对着它改。
 *
 * 为什么清空放在提交开始时而不是成功时：
 *   用户改完重试，旧的错误应该立刻消失，
 *   否则会出现"新的请求还在路上，屏幕上却挂着上一次的报错"的错觉。
 */
const submitError = ref('')

const submit = async () =>
{
  if (!formRef.value) return

  submitError.value = ''

  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return

  submitting.value = true
  try
  {
    // 拼装 payload：type 来自 prop，其他字段来自表单
    const payload: CreateListingPayload = {
      type: props.type,
      ...form
    }
    // 非账号类分类，清空三个账号专属字段
    if (!isAccountCategory.value)
    {
      payload.serverName = null
      payload.accountLevel = null
      payload.characterName = null
    }
    // 图片：把"保留下来的已有图片"拼成逗号分隔串整体提交。
    // 传空串而不是 null —— null 在后端表示"不动原有图片"，
    // 而这里用户可能刚刚把最后一张也删了，必须真的写空。
    payload.images = keptImages.value.join(',')

    // 新建和编辑的差别只在这几行，摆在一起方便对照
    const isEditMode = isEdit.value && props.listingId !== null
    const listingId = isEditMode
      ? props.listingId!
      : (await createListing(payload)).data.id

    if (isEditMode)
    {
      await updateListing(listingId, payload)
    }

    // 新增的图片走单独的上传接口（它只做追加，不做替换）。
    // 上面的 PUT 已经把保留的图片写成最终列表了，这里接着往后加即可
    if (imageList.value.length > 0)
    {
      try
      {
        await uploadImages(listingId, imageList.value)
      }
      catch
      {
        message.warning(isEditMode
          ? '内容已保存，但图片上传失败，可稍后再试'
          : '信息已发布，但图片上传失败，可稍后编辑重传')
      }
    }

    message.success(isEditMode ? '保存成功' : '发布成功')
    router.replace(`/listing/${listingId}`)
  }
  catch (e)
  {
    // 拦截器已经弹过提示，这里只负责把消息留在页面上。
    // request.ts 对业务失败 reject 的是 new Error(data.message)，
    // 所以 message 就是后端那句"标题长度必须在 2-50 个字符之间"之类的话
    submitError.value = e instanceof Error && e.message
      ? e.message
      : (isEdit.value ? '保存失败，请稍后重试' : '发布失败，请稍后重试')
  }
  finally
  {
    submitting.value = false
  }
}

/* ============ 生命周期 ============ */

onMounted(async () =>
{
  try
  {
    const res = await fetchCategories()
    categories.value = res.data
  }
  catch
  {
    message.error('加载分类失败，请刷新重试')
  }
})
</script>

<template>
  <div class="publish-page">
    <div class="publish-container">
      <h2 class="page-title">{{ title }}</h2>

      <!-- a-form：AntD 表单
           - layout="horizontal" + label-col：label 在左、控件在右（对应 Element 的 label-position="right" + label-width）
           - 手机上再通过 CSS 把 label 压成整行，见文件末尾的 @include mobile -->
      <a-form
        ref="formRef"
        :model="form"
        :rules="rules"
        layout="horizontal"
        :label-col="{ style: { width: '90px' } }"
        :wrapper-col="{ style: { flex: 1 } }"
        size="large"
      >
        <!-- name 对应 rules 里的 key（Element 里这个属性叫 prop） -->
        <a-form-item label="分类" name="categoryId">
          <a-select
            v-model:value="form.categoryId"
            placeholder="请选择分类"
            style="width: 240px"
          >
            <a-select-option
              v-for="c in categories"
              :key="c.id"
              :value="c.id"
            >
              {{ c.name }}
            </a-select-option>
          </a-select>
        </a-form-item>

        <!-- validate-trigger="blur"：文本类字段失焦才校验，输入过程中不飘红 -->
        <a-form-item label="标题" name="title" validate-trigger="blur">
          <a-input
            v-model:value="form.title"
            placeholder="一句话概括"
            :maxlength="50"
            show-count
          />
        </a-form-item>

        <a-form-item label="详细描述" name="description">
          <a-textarea
            v-model:value="form.description"
            :rows="6"
            :placeholder="descriptionPlaceholder"
            :maxlength="2000"
            show-count
          />
        </a-form-item>

        <a-form-item :label="priceLabel" name="price">
          <a-input-number
            v-model:value="form.price"
            :min="0"
            :precision="2"
            :step="10"
            placeholder="留空表示面议"
            style="width: 240px"
          />
          <span class="hint">{{ priceHint }}</span>
        </a-form-item>

        <a-form-item :label="`图片(最多${MAX_IMAGES}张)`">
          <!-- 编辑模式：先把服务器上已有的图列出来，每张右上角一个删除按钮。
               这些图不需要重新上传，提交时只把保留下来的 URL 拼进 payload -->
          <div v-if="isEdit && keptImages.length > 0" class="kept-images">
            <div
              v-for="url in keptImages"
              :key="url"
              class="kept-image"
            >
              <a-image :src="url" :width="104" :height="104" :style="{ objectFit: 'cover' }" />
              <button
                type="button"
                class="kept-image__remove"
                :aria-label="`删除图片 ${url}`"
                @click="removeKeptImage(url)"
              >
                <CloseOutlined />
              </button>
            </div>
          </div>

          <!-- 新选的图：本地 File[]，提交时走上传接口追加 -->
          <ImageUploader
            v-if="remainingSlots > 0"
            v-model="imageList"
            :max="remainingSlots"
          />

          <div class="hint">
            JPEG/PNG/WEBP，单张不超过 5MB
            <template v-if="isEdit && keptImages.length > 0">
              ；已有 {{ keptImages.length }} 张，还能再加 {{ remainingSlots }} 张
            </template>
          </div>
        </a-form-item>

        <a-form-item label="联系方式" name="contact" validate-trigger="blur">
          <a-input
            v-model:value="form.contact"
            placeholder="微信 / QQ / 手机号，方便对方联系"
            :maxlength="100"
          />
        </a-form-item>

        <template v-if="isAccountCategory">
          <a-divider>账号信息</a-divider>

          <a-form-item label="服务器名" name="serverName">
            <a-input
              v-model:value="form.serverName"
              placeholder="如：华夏一区"
              :maxlength="50"
            />
          </a-form-item>

          <a-form-item label="账号等级" name="accountLevel">
            <a-input-number
              v-model:value="form.accountLevel"
              :min="1"
              :max="999"
              placeholder="如 85"
              style="width: 200px"
            />
          </a-form-item>

          <a-form-item label="角色名" name="characterName">
            <a-input
              v-model:value="form.characterName"
              placeholder="游戏内角色名"
              :maxlength="50"
            />
          </a-form-item>
        </template>

        <!-- 提交失败的常驻提示（tasks.md T072）
             用 a-alert 而不是只弹 toast：错误要一直留在屏幕上，
             用户才能对着它逐条改，而不是"刚才好像闪了一下红字" -->
        <a-form-item v-if="submitError">
          <a-alert
            :message="submitError"
            type="error"
            :closable="true"
            show-icon
            @close="submitError = ''"
          />
        </a-form-item>

        <a-form-item>
          <a-button
            type="primary"
            size="large"
            class="btn-gradient"
            :loading="submitting"
            @click="submit"
          >
            {{ submitText }}
          </a-button>
          <a-button size="large" @click="router.push('/')">取消</a-button>
        </a-form-item>
      </a-form>
    </div>
  </div>
</template>

<style scoped lang="scss">
// @use：SCSS 模块导入，把 responsive.scss 里的 mixin 引入本作用域
@use "@/assets/styles/responsive" as *;

.publish-page
{
    min-height: calc(100vh - var(--header-height));
    padding: 32px 16px 48px;

    @include mobile
    {
        /* 手机：贴边显示（左右无 padding），减少视觉截断 */
        padding: 16px 0;
    }
}

.publish-container
{
    /* PC：最大 860px 居中，让长表单不会横向拉太开；手机：占满 */
    max-width: 860px;
    margin: 0 auto;
    background: var(--bg-card);
    border: 1px solid var(--border-lighter);
    border-radius: var(--radius-lg);
    padding: 36px;
    box-shadow: var(--shadow-sm);

    @include mobile
    {
        padding: 16px;
        /* 贴边显示时把圆角去掉，视觉上更"整块屏幕都是表单" */
        border-radius: 0;
    }
}

.page-title
{
    display: flex;
    align-items: center;
    gap: 10px;
    margin: 0 0 28px 0;
    font-size: 24px;
    font-weight: 700;
    color: var(--text-primary);

    &::before
    {
        content: '';
        width: 4px;
        height: 22px;
        border-radius: 999px;
        background: var(--gradient-brand);
    }

    @include mobile
    {
        font-size: 20px;
        margin-bottom: 18px;
    }
}

.hint
{
    margin-left: 8px;
    color: var(--text-secondary);
    font-size: 13px;
}

/* —— 编辑模式：已有图片列表 —— */
.kept-images
{
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin-bottom: 8px;
}

.kept-image
{
    position: relative;
    border-radius: var(--radius-sm);
    overflow: hidden;
    border: 1px solid var(--border-lighter);
}

/* 删除按钮压在图片右上角。
   用半透明黑底而不是白底：白底在浅色图片上会完全看不见 */
.kept-image__remove
{
    position: absolute;
    top: 2px;
    right: 2px;
    width: 22px;
    height: 22px;
    display: flex;
    align-items: center;
    justify-content: center;
    border: none;
    border-radius: 50%;
    background: rgba(0, 0, 0, 0.55);
    color: #fff;
    font-size: 11px;
    cursor: pointer;
    padding: 0;

    &:hover
    {
        background: rgba(0, 0, 0, 0.75);
    }
}

/* ═══════════ 手机端表单适配 ═══════════
   问题：模板里 a-select / a-input-number 用了 style="width: 240px"
         在 <400px 的手机屏上会被内边距挤到溢出
   方案：mobile 下强制 100% 宽度（!important 覆盖内联 style），
         并把 label 从"左侧对齐" 变成 "顶部左对齐" 更省横向空间 */
@include mobile
{
    /* :deep 穿透 scoped，触达 a-form 内部的元素 */
    :deep(.ant-form-item-label)
    {
        text-align: left;
        padding-bottom: 4px;
        /* label-col 是父级 a-form 定的 90px；手机上让 label 全宽自己一行 */
        width: 100% !important;
        flex: 0 0 100% !important;
        max-width: 100% !important;
    }

    :deep(.ant-form-item-control)
    {
        /* 内容区从 label 下方开始，去掉左侧 margin */
        margin-left: 0 !important;
        flex: 1 1 100% !important;
        max-width: 100% !important;
    }

    /* 强制所有输入类控件占满整行 */
    :deep(.ant-select),
    :deep(.ant-input-number),
    :deep(.ant-input),
    :deep(.ant-input-affix-wrapper)
    {
        width: 100% !important;
    }

    /* .hint 手机上换行显示，别挤到输入框旁边 */
    .hint
    {
        display: block;
        margin-left: 0;
        margin-top: 4px;
    }
}
</style>
