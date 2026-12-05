<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { register } from '@/api/auth'

const router = useRouter()

// —— 表单模型 ——
const form = reactive({
  username: '',
  password: '',
  passwordConfirm: '',
  nickname: '',
  contact: ''
})

// —— 表单引用（用来在提交前调 validate()）——
const formRef = ref<FormInstance>()

// 是否正在提交（防止连点）
const submitting = ref(false)

/**
 * 注册失败的常驻提示（tasks.md T072）
 * 典型错误："用户名已存在"。这条必须留在屏幕上 ——
 * 用户要回头改用户名，闪一下就没了等于什么也没说
 */
const submitError = ref('')

/**
 * 自定义校验器：确认密码必须与密码一致
 *
 * AntD 用 async-validator，校验器有两种写法：回调式和 Promise 式。
 * 这里用 Promise 式 —— 少一层 callback，读起来就是普通的 if/return。
 * 校验失败时 reject 一个 Error，它的 message 会显示在字段下方。
 */
function validatePasswordConfirm(_rule: unknown, value: string): Promise<void>
{
  if (!value)
  {
    return Promise.reject(new Error('请再次输入密码'))
  }
  if (value !== form.password)
  {
    return Promise.reject(new Error('两次输入的密码不一致'))
  }
  return Promise.resolve()
}

/**
 * 校验规则
 * 前端规则和后端 RegisterRequest DTO 上的注解完全对应，
 * 一处提示 = 提前反馈；另一处（服务端）= 安全底线
 */
const rules = {
  username: [
    { required: true, message: '请输入用户名' },
    { min: 3, max: 20, message: '用户名长度必须在 3-20 个字符之间' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '用户名只能包含字母、数字和下划线' }
  ],
  password: [
    { required: true, message: '请输入密码' },
    {
      pattern: /^(?=.*[a-zA-Z])(?=.*\d).{8,}$/,
      message: '密码至少 8 位，且必须同时包含字母和数字'
    }
  ],
  passwordConfirm: [
    { validator: validatePasswordConfirm }
  ],
  nickname: [
    { max: 20, message: '昵称最多 20 个字符' }
  ],
  contact: [
    { max: 50, message: '联系方式最多 50 个字符' },
    // 与后端 @ValidContact 白名单一致（tasks.md T077）。
    // 注册时填的联系方式会被回填到发布表单、最终展示在详情页上，
    // 所以这一处校验对应的是"能不能安全展示"，不是"能不能联系上"
    {
      pattern: /^[一-龥a-zA-Z0-9\-_@.:/+ ]+$/,
      message: '只能包含中英文、数字和 - _ + @ . : / 空格'
    }
  ]
}

/**
 * 提交表单
 * 1. 触发所有字段的校验，任一失败则终止
 * 2. 调 API 注册
 * 3. 成功跳登录页
 */
async function handleSubmit()
{
  if (!formRef.value) return

  submitError.value = ''

  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return

  submitting.value = true
  try
  {
    await register({
      username: form.username,
      password: form.password,
      // 空字符串转 undefined，避免后端 @Size(max=20) 校验空串通过但 setter 保存空
      nickname: form.nickname || undefined,
      contact: form.contact || undefined
    })
    message.success('注册成功，请登录')
    // 跳登录页，并把用户名带过去（登录页可以自动填充）
    router.push({ path: '/login', query: { username: form.username } })
  }
  catch (e)
  {
    // 拦截器已弹 message，这里把消息留在表单上
    submitError.value = e instanceof Error && e.message
      ? e.message
      : '注册失败，请稍后重试'
  }
  finally
  {
    submitting.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="auth-shell">
      <div class="brand">
        <span class="brand-mark">逍</span>
        <span class="brand-name">逍遥集市</span>
      </div>

      <div class="card">
        <h2 class="title">创建你的账号</h2>
        <p class="subtitle">免费注册，发布信息、收藏商品、联系卖家</p>

      <!-- a-form：Ant Design 表单容器；:model 绑定数据，:rules 绑定校验规则 -->
      <!-- ref="formRef" 是模板引用，会赋值给 <script> 里同名的 ref 变量 -->
      <!-- layout="vertical" 让 label 显示在输入框上方，移动端更友好 -->
      <!-- @finish：AntD 的提交事件，校验全通过才触发（不用 @submit.prevent，
           否则会和 a-form 内部的 submit 处理重复执行） -->
      <a-form
        ref="formRef"
        :model="form"
        :rules="rules"
        layout="vertical"
        size="large"
        @finish="handleSubmit"
      >
        <!-- 注册失败提示（tasks.md T072）：常见的是"用户名已存在" -->
        <a-alert
          v-if="submitError"
          :message="submitError"
          type="error"
          :closable="false"
          show-icon
          class="form-error"
        />

        <!-- name 属性对应 rules 里的 key（Element 里这个属性叫 prop） -->
        <!-- validate-trigger="blur"：失焦才校验，输入过程中不飘红 -->
        <a-form-item label="用户名" name="username" validate-trigger="blur">
          <a-input
            v-model:value="form.username"
            placeholder="3-20 位字母/数字/下划线"
            allow-clear
          />
        </a-form-item>

        <a-form-item label="密码" name="password" validate-trigger="blur">
          <a-input-password
            v-model:value="form.password"
            placeholder="≥8 位，字母 + 数字"
          />
        </a-form-item>

        <a-form-item label="确认密码" name="passwordConfirm" validate-trigger="blur">
          <a-input-password
            v-model:value="form.passwordConfirm"
            placeholder="再次输入密码"
          />
        </a-form-item>

        <a-form-item label="昵称（选填）" name="nickname" validate-trigger="blur">
          <a-input
            v-model:value="form.nickname"
            placeholder="留空则默认使用用户名"
            allow-clear
          />
        </a-form-item>

        <a-form-item label="联系方式（选填）" name="contact" validate-trigger="blur">
          <a-input
            v-model:value="form.contact"
            placeholder="QQ / 微信 / 手机等，用于联系交易"
            allow-clear
          />
        </a-form-item>

        <a-button
          type="primary"
          size="large"
          class="submit-btn"
          :loading="submitting"
          html-type="submit"
        >
          注册
        </a-button>

        <div class="footer">
          已有账号？
          <router-link to="/login" class="link">直接登录</router-link>
          <span class="sep">·</span>
          <router-link to="/" class="link">返回首页</router-link>
        </div>
      </a-form>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
// @use：SCSS 模块导入，把 responsive.scss 里的 mixin 引入本作用域
@use "@/assets/styles/responsive" as *;

.page
{
    position: relative;
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 24px;
    overflow: hidden;
    background: var(--gradient-hero);

    &::before,
    &::after
    {
        content: '';
        position: absolute;
        border-radius: 50%;
        pointer-events: none;
    }

    &::before
    {
        width: 520px;
        height: 520px;
        top: -220px;
        left: -120px;
        background: radial-gradient(circle, rgba(255, 255, 255, 0.24), transparent 65%);
    }

    &::after
    {
        width: 460px;
        height: 460px;
        bottom: -240px;
        right: -100px;
        background: radial-gradient(circle, rgba(6, 182, 212, 0.3), transparent 65%);
    }
}

.auth-shell
{
    position: relative;
    z-index: 1;
    width: 100%;
    max-width: 440px;
}

.brand
{
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 10px;
    margin-bottom: 18px;
    color: #fff;
}

.brand-mark
{
    width: 38px;
    height: 38px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    border-radius: 12px;
    background: rgba(255, 255, 255, 0.16);
    border: 1px solid rgba(255, 255, 255, 0.28);
    font-size: 20px;
    font-weight: 700;
}

.brand-name
{
    font-size: 20px;
    font-weight: 700;
    letter-spacing: 0.02em;
}

.card
{
    width: 100%;
    background: var(--bg-card);
    border-radius: var(--radius-xl);
    padding: 34px 32px 28px;
    box-shadow: 0 30px 80px -30px rgba(15, 23, 42, 0.65);

    @include mobile
    {
        padding: 24px 20px 20px;
        border-radius: var(--radius-lg);
    }
}

.title
{
    text-align: center;
    color: var(--text-primary);
    margin-bottom: 6px;
    font-size: 24px;
    font-weight: 700;

    @include mobile
    {
        font-size: 20px;
    }
}

.subtitle
{
    text-align: center;
    color: var(--text-secondary);
    font-size: 13px;
    margin: 0 0 22px;
}

.submit-btn
{
    width: 100%;
    margin-top: 8px;
}

.footer
{
    text-align: center;
    margin-top: 16px;
    font-size: 13px;
    color: var(--text-secondary);
}

.link
{
    color: var(--color-primary);
    text-decoration: none;

    &:hover
    {
        text-decoration: underline;
    }
}

.sep
{
    margin: 0 6px;
    color: var(--border-base);
}

/* 错误提示与第一个输入框之间留出间距 */
.form-error
{
    margin-bottom: 18px;
}
</style>
