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
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import ImageUploader from '@/components/ImageUploader.vue'
import {
  fetchCategories,
  createListing,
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
}>(), {
  title: '发布信息',
  descriptionPlaceholder: '尽可能详细地描述你要发布的内容',
  priceLabel: '价格',
  priceHint: '元；留空 = 面议',
  submitText: '立即发布'
})

const router = useRouter()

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
  categoryId: 0,
  title: '',
  description: '',
  price: null as number | null,
  contact: '',
  serverName: null as string | null,
  accountLevel: null as number | null,
  characterName: null as string | null
})

const imageList = ref<File[]>([])
const MAX_IMAGES = 5

/* ============ 校验规则 ============ */

const rules = reactive<FormRules>({
  categoryId: [
    { required: true, message: '请选择分类', trigger: 'change' },
    {
      validator: (_r, v, cb) => (v && v > 0) ? cb() : cb(new Error('请选择分类')),
      trigger: 'change'
    }
  ],
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { min: 2, max: 50, message: '标题长度 2-50 个字符', trigger: 'blur' }
  ],
  description: [
    { required: true, message: '请输入详细描述', trigger: 'blur' },
    { min: 5, max: 2000, message: '描述长度 5-2000 个字符', trigger: 'blur' }
  ],
  contact: [
    { required: true, message: '请填写联系方式', trigger: 'blur' },
    { min: 2, max: 100, message: '联系方式长度 2-100 个字符', trigger: 'blur' }
  ]
})

/* ============ 提交 ============ */

const formRef = ref<FormInstance>()
const submitting = ref(false)

const submit = async () =>
{
  if (!formRef.value) return

  const valid = await formRef.value.validate().catch(() => false)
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

    const res = await createListing(payload)
    const listingId = res.data.id

    if (imageList.value.length > 0)
    {
      try
      {
        await uploadImages(listingId, imageList.value)
      }
      catch
      {
        ElMessage.warning('信息已发布，但图片上传失败，可稍后编辑重传')
      }
    }

    ElMessage.success('发布成功')
    router.replace(`/listing/${listingId}`)
  }
  catch
  {
    // 拦截器已弹提示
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
    ElMessage.error('加载分类失败，请刷新重试')
  }
})
</script>

<template>
  <div class="publish-page">
    <div class="publish-container">
      <h2 class="page-title">{{ title }}</h2>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="90px"
        label-position="right"
        size="large"
      >
        <el-form-item label="分类" prop="categoryId">
          <el-select
            v-model="form.categoryId"
            placeholder="请选择分类"
            style="width: 240px"
          >
            <el-option
              v-for="c in categories"
              :key="c.id"
              :label="c.name"
              :value="c.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="标题" prop="title">
          <el-input
            v-model="form.title"
            placeholder="一句话概括"
            maxlength="50"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="详细描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="6"
            :placeholder="descriptionPlaceholder"
            maxlength="2000"
            show-word-limit
          />
        </el-form-item>

        <el-form-item :label="priceLabel">
          <el-input-number
            v-model="form.price"
            :min="0"
            :precision="2"
            :step="10"
            placeholder="留空表示面议"
            style="width: 240px"
          />
          <span class="hint">{{ priceHint }}</span>
        </el-form-item>

        <el-form-item :label="`图片(最多${MAX_IMAGES}张)`">
          <ImageUploader v-model="imageList" :max="MAX_IMAGES" />
          <div class="hint">JPEG/PNG/WEBP，单张不超过 5MB</div>
        </el-form-item>

        <el-form-item label="联系方式" prop="contact">
          <el-input
            v-model="form.contact"
            placeholder="微信 / QQ / 手机号，方便对方联系"
            maxlength="100"
          />
        </el-form-item>

        <template v-if="isAccountCategory">
          <el-divider>账号信息</el-divider>

          <el-form-item label="服务器名">
            <el-input
              v-model="form.serverName"
              placeholder="如：华夏一区"
              maxlength="50"
            />
          </el-form-item>

          <el-form-item label="账号等级">
            <el-input-number
              v-model="form.accountLevel"
              :min="1"
              :max="999"
              placeholder="如 85"
              style="width: 200px"
            />
          </el-form-item>

          <el-form-item label="角色名">
            <el-input
              v-model="form.characterName"
              placeholder="游戏内角色名"
              maxlength="50"
            />
          </el-form-item>
        </template>

        <el-form-item>
          <el-button
            type="primary"
            :loading="submitting"
            @click="submit"
          >
            {{ submitText }}
          </el-button>
          <el-button @click="router.push('/')">取消</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.publish-page
{
  min-height: calc(100vh - 60px);
  background: #f5f5f5;
  padding: 24px 16px;
}

.publish-container
{
  max-width: 800px;
  margin: 0 auto;
  background: #fff;
  border-radius: 8px;
  padding: 32px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
}

.page-title
{
  margin: 0 0 24px 0;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}

.hint
{
  margin-left: 8px;
  color: #909399;
  font-size: 13px;
}

@media (max-width: 767px)
{
  .publish-page
  {
    padding: 12px 0;
  }

  .publish-container
  {
    padding: 16px;
    border-radius: 0;
  }

  :deep(.el-form-item__label)
  {
    text-align: left;
    padding-bottom: 4px;
  }
}
</style>
