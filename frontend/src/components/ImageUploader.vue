<script setup lang="ts">
/**
 * 图片上传组件（可复用）
 *
 * 职责：
 *   - 封装 el-upload 的类型/大小/数量校验和 UploadUserFile ↔ File 转换
 *   - 对外只暴露一个简单的 v-model: File[]
 *
 * 使用示例：
 *   <ImageUploader v-model="files" :max="5" />
 *   <!-- files 会是 File[] 类型，直接丢给 uploadImages 就行 -->
 *
 * 设计取舍：
 *   - 只做"选图 + 预览 + 校验"，不承担"发到后端"的职责
 *     → 因为上传时机由业务决定（发布时才知道 listingId）
 *   - 校验规则和 T039 的 FileStorageService 保持一致（JPEG/PNG/WEBP，≤5MB）
 */
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadFile, UploadFiles, UploadUserFile } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

/**
 * defineProps：Vue 3 编译时宏，声明组件接收的 props
 * 泛型 <Props> 直接把 TS 类型声明当作 props 定义，比选项式 API 更简洁
 */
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

/**
 * defineEmits：Vue 3 编译时宏，声明组件对外抛出的事件
 * 'update:modelValue' 与 defineProps 的 modelValue 配合，实现 v-model 双向绑定
 */
const emit = defineEmits<{
  (e: 'update:modelValue', files: File[]): void
}>()

/**
 * 内部状态：el-upload 需要的是 UploadUserFile[]（含 uid/status/name/raw 等元信息）
 * 我们在内部维护这份状态，向外只 emit 精简后的 File[]
 */
const fileList = ref<UploadUserFile[]>([])

/**
 * 允许的 MIME 类型白名单
 * 与后端 FileStorageService.ALLOWED_CONTENT_TYPES 保持一致
 */
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp']

/**
 * 选中新文件前的校验（el-upload 会在文件被加入 fileList 前调用）
 * 返回 false 会阻止该文件被加入
 */
const beforeUpload = (file: File): boolean =>
{
  if (!ALLOWED_TYPES.includes(file.type))
  {
    ElMessage.error('仅支持 JPEG / PNG / WEBP 格式')
    return false
  }
  if (file.size > props.maxSize)
  {
    // Math.round 让 MB 数字看着舒服
    const mb = Math.round(props.maxSize / 1024 / 1024)
    ElMessage.error(`单张图片不能超过 ${mb}MB`)
    return false
  }
  return true
}

/**
 * 数量超限提示
 * el-upload 在用户"一次选中多个 & 加起来超过 limit"时会触发
 */
const onExceed = () =>
{
  ElMessage.warning(`最多上传 ${props.max} 张图片`)
}

/**
 * 文件变动统一入口
 * 无论是"新增"（on-change）还是"删除"（on-remove），
 * 都在这里把最新的 UploadUserFile[] 转换成 File[] 并 emit 出去
 *
 * 为什么用 on-change 而不是 on-success？
 * 因为 :auto-upload="false"，永远不会触发 on-success
 */
const syncOutward = (files: UploadFiles) =>
{
  fileList.value = files as UploadUserFile[]

  // 提取原生 File —— 类型谓词 `f is File` 让 TS 相信过滤后无 undefined
  const rawFiles = fileList.value
    .map(f => f.raw)
    .filter((f): f is File => !!f)

  emit('update:modelValue', rawFiles)
}

const onChange = (_file: UploadFile, files: UploadFiles) => syncOutward(files)
const onRemove = (_file: UploadFile, files: UploadFiles) => syncOutward(files)

/**
 * 监听外部把 modelValue 清空的场景（如提交成功后重置表单）
 *
 * watch：Vue 组合式 API，观察响应式源的变化并执行回调
 * 第一个参数是 getter 函数，第二个参数是回调 (newVal, oldVal) => {...}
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
  <el-upload
    v-model:file-list="fileList"
    list-type="picture-card"
    :auto-upload="false"
    :limit="max"
    :accept="accept"
    :before-upload="beforeUpload"
    :on-exceed="onExceed"
    :on-change="onChange"
    :on-remove="onRemove"
  >
    <el-icon><Plus /></el-icon>
  </el-upload>
</template>
