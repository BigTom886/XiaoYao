<script setup lang="ts">
/**
 * 图片上传组件（可复用）
 *
 * 职责：
 *   - 封装 a-upload 的类型/大小/数量校验和 UploadFile ↔ File 转换
 *   - 对外只暴露一个简单的 v-model: File[]
 *
 * 使用示例：
 *   <ImageUploader v-model="files" :max="5" />
 *   <!-- files 会是 File[] 类型，直接丢给 uploadImages 就行 -->
 *
 * 设计取舍：
 *   - 只做"选图 + 预览 + 校验"，不承担"发到后端"的职责
 *     → 因为上传时机由业务决定（发布时才知道 listingId）
 *   - 校验规则和 FileStorageService 保持一致（JPEG/PNG/WEBP，≤5MB）
 */
import { ref, watch } from 'vue'
import { message, Upload } from 'ant-design-vue'
import type { UploadFile } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'

const props = withDefaults(defineProps<{
  /** v-model 绑定的原生 File 数组 */
  modelValue: File[]
  /** 最多可上传的图片数量，默认 5 */
  max?: number
  /** 单张最大字节数，默认 5MB */
  maxSize?: number
  /** accept 属性透传给 input，用于收窄选择器过滤范围 */
  accept?: string
}>(), {
  max: 5,
  maxSize: 5 * 1024 * 1024,
  accept: 'image/jpeg,image/png,image/webp'
})

const emit = defineEmits<{
  (e: 'update:modelValue', files: File[]): void
}>()

/**
 * a-upload 需要的文件列表（含 uid/name/status 等元信息）
 * 内部维护这份状态，向外只 emit 精简后的 File[]
 */
const fileList = ref<UploadFile[]>([])

/**
 * 允许的 MIME 类型白名单
 * 与后端 FileStorageService.ALLOWED_CONTENT_TYPES 保持一致
 */
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp']

/**
 * 选中文件前的校验
 *
 * 返回值决定 a-upload 接下来怎么做，这里有三个出口，别搞混：
 *   - 返回 Upload.LIST_IGNORE：文件被彻底丢弃，不进列表 —— 用于校验不通过
 *   - 返回 false：文件进列表但**不上传** —— 用于校验通过（本项目自行决定上传时机）
 *   - 返回 true / 不返回：立刻自动上传，我们不需要
 *
 * 为什么不直接用 false 挡非法文件：
 *   那样用户选了一个 PDF，列表里会多出一张无法预览的破图 ——
 *   看起来像是"传上去了"，实际上后端会拒。LIST_IGNORE 干脆不出现。
 */
const beforeUpload = (file: File) =>
{
  if (!ALLOWED_TYPES.includes(file.type))
  {
    message.error('仅支持 JPEG / PNG / WEBP 格式')
    return Upload.LIST_IGNORE
  }
  if (file.size > props.maxSize)
  {
    // Math.round 让 MB 数字看着舒服
    const mb = Math.round(props.maxSize / 1024 / 1024)
    message.error(`单张图片不能超过 ${mb}MB`)
    return Upload.LIST_IGNORE
  }
  return false
}

/**
 * 文件列表变动统一入口（新增、删除都会走这里）
 *
 * fileList 是 a-upload 交回来的最新列表，直接同步给内部状态，
 * 再把其中的原生 File 提取出来 emit 给父组件
 */
function handleChange(info: { fileList: UploadFile[] })
{
  const next = info.fileList

  // 数量超限：AntD 的 max-count 会自动拦住"选择"，但拖拽/连续选择时
  // 有可能一次进来多个，这里兜一道底
  if (next.length > props.max)
  {
    message.warning(`最多上传 ${props.max} 张图片`)
    fileList.value = next.slice(0, props.max)
  }
  else
  {
    fileList.value = next
  }

  // 提取原生 File
  //
  // originFileObj 的类型是 RcFile | undefined —— RcFile 是 File 的子类型，
  // 比浏览器原生 File 多一个 uid 字段。emit 出去的类型是 File[]，
  // 而子类型数组可以安全赋给父类型数组，所以这里不需要手动剥掉 uid。
  //
  // 类型谓词必须写成 `f is RcFile`（也就是原类型本身）：
  // 写成 `f is File` 编译器会报错 —— File 反而不是 RcFile 的子类型，
  // 缺 uid/lastModifiedDate 等字段。
  type RcFileLike = NonNullable<UploadFile['originFileObj']>
  const rawFiles = fileList.value
    .map(f => f.originFileObj)
    .filter((f): f is RcFileLike => !!f)

  emit('update:modelValue', rawFiles)
}

/**
 * 监听外部把 modelValue 清空的场景（如提交成功后重置表单）
 *
 * watch：Vue 组合式 API，观察响应式源的变化并执行回调
 */
watch(
  () => props.modelValue,
  (newVal) =>
  {
    if (newVal.length === 0 && fileList.value.length > 0)
    {
      fileList.value = []
    }
  }
)
</script>

<template>
  <a-upload
    v-model:file-list="fileList"
    list-type="picture-card"
    :accept="accept"
    :before-upload="beforeUpload"
    :max-count="max"
    @change="handleChange"
  >
    <!-- 到达上限后隐藏"+"按钮，避免用户点了没反应还以为是坏了 -->
    <div v-if="fileList.length < max" class="upload-trigger">
      <PlusOutlined />
      <div class="upload-text">上传</div>
    </div>
  </a-upload>
</template>

<style scoped>
.upload-trigger
{
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  color: var(--text-secondary);
}

.upload-text
{
  font-size: 12px;
}
</style>
