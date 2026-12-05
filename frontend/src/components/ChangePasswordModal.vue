<script setup lang="ts">
/**
 * 修改密码弹窗
 *
 * 为什么做成弹窗而不是独立页面：
 *   改密码是个"偶尔用一次"的小动作，为它单开一个路由（还得配面包屑、返回按钮）
 *   比弹窗重得多。用户从下拉菜单点进来，改完关掉，流程更短。
 *
 * 三个字段：原密码、新密码、确认新密码。
 * 确认密码只在前端校验 —— 后端不需要它，它存在的唯一目的是防手滑打错。
 */
import { ref, reactive, watch } from 'vue'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { changePassword } from '@/api/auth'

const props = defineProps<{
  open: boolean
}>()

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void
}>()

const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

/**
 * 确认密码校验：必须和新密码一致
 *
 * AntD（async-validator）的校验器返回 Promise，失败时 reject 一个 Error，
 * 它的 message 会显示在字段下方。
 */
function validateConfirm(_rule: unknown, value: string): Promise<void>
{
  if (!value)
  {
    return Promise.reject(new Error('请再次输入新密码'))
  }
  if (value !== form.newPassword)
  {
    return Promise.reject(new Error('两次输入的新密码不一致'))
  }
  return Promise.resolve()
}

/**
 * 新密码不能和原密码一样
 *
 * 后端也会拦，但这里先拦一下能省一次请求 ——
 * 更重要的是：填完才发现"和原来一样"，会让人觉得自己白填了。
 */
function validateNew(_rule: unknown, value: string): Promise<void>
{
  if (!value)
  {
    return Promise.reject(new Error('请输入新密码'))
  }
  if (!/^(?=.*[a-zA-Z])(?=.*\d).{8,}$/.test(value))
  {
    return Promise.reject(new Error('新密码至少 8 位，且必须同时包含字母和数字'))
  }
  if (value === form.oldPassword)
  {
    return Promise.reject(new Error('新密码不能与原密码相同'))
  }
  return Promise.resolve()
}

const rules = {
  oldPassword: [{ required: true, message: '请输入原密码' }],
  newPassword: [{ validator: validateNew }],
  confirmPassword: [{ validator: validateConfirm }]
}

/** 关闭时把表单恢复干净，下次打开不会看到上次的输入和红字 */
function resetForm()
{
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  submitError.value = ''
  formRef.value?.clearValidate()
}

watch(
  () => props.open,
  (open) =>
  {
    if (!open)
    {
      resetForm()
    }
  }
)

async function handleSubmit()
{
  if (!formRef.value) return
  submitError.value = ''

  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return

  submitting.value = true
  try
  {
    await changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword
    })
    message.success('密码已修改')
    emit('update:open', false)
  }
  catch (e)
  {
    // 拦截器已弹过 toast，这里把原因留在弹窗里 ——
    // "原密码不正确"这种提示如果只是闪一下，用户会怀疑自己是不是点错了按钮
    submitError.value = e instanceof Error && e.message
      ? e.message
      : '修改失败，请稍后重试'
  }
  finally
  {
    submitting.value = false
  }
}
</script>

<template>
  <a-modal
    :open="open"
    title="修改密码"
    :width="420"
    :mask-closable="false"
    :footer="null"
    @cancel="emit('update:open', false)"
  >
    <a-form
      ref="formRef"
      :model="form"
      :rules="rules"
      layout="vertical"
    >
      <!-- validate-trigger="blur"：失焦才校验，输入过程中不飘红 -->
      <a-form-item label="原密码" name="oldPassword" validate-trigger="blur">
        <a-input-password
          v-model:value="form.oldPassword"
          placeholder="请输入当前密码"
          autocomplete="current-password"
        />
      </a-form-item>

      <a-form-item label="新密码" name="newPassword" validate-trigger="blur">
        <a-input-password
          v-model:value="form.newPassword"
          placeholder="≥8 位，字母 + 数字"
          autocomplete="new-password"
        />
      </a-form-item>

      <a-form-item label="确认新密码" name="confirmPassword" validate-trigger="blur">
        <a-input-password
          v-model:value="form.confirmPassword"
          placeholder="再次输入新密码"
          autocomplete="new-password"
        />
      </a-form-item>

      <a-alert
        v-if="submitError"
        :message="submitError"
        type="error"
        show-icon
        :closable="false"
        class="form-error"
      />

      <div class="modal-footer">
        <a-button @click="emit('update:open', false)">取消</a-button>
        <a-button type="primary" :loading="submitting" @click="handleSubmit">
          确认修改
        </a-button>
      </div>
    </a-form>
  </a-modal>
</template>

<style scoped>
.form-error
{
  margin-bottom: 16px;
}

.modal-footer
{
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
