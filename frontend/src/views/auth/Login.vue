<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { login } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

// —— 表单模型 ——
const form = reactive({
  username: '',
  password: ''
})

const formRef = ref<FormInstance>()

/**
 * 登录失败的常驻提示（tasks.md T072）
 *
 * 登录错误特别需要留在屏幕上：
 *   "用户名或密码错误"这条提示如果只是闪一下，
 *   用户很容易以为自己手滑点错了按钮，然后再输一遍同样的密码。
 *   留在输入框上方，他能清楚知道"是我刚才那组账密不对"。
 */
const submitError = ref('')

const submitting = ref(false)

/**
 * 登录规则相对宽松：只校验非空
 *   - 用户名长度/字符规则不在登录时校验（历史用户可能有旧规则）
 *   - 密码复杂度也不校验（同理，让服务端返回统一的"用户名或密码错误"更安全）
 *
 * AntD 的规则不写 trigger —— 触发时机统一由 Form.Item 的 validate-trigger 决定
 */
const rules = {
  username: [{ required: true, message: '请输入用户名' }],
  password: [{ required: true, message: '请输入密码' }]
}

/**
 * 提交登录
 * 1. 前端校验
 * 2. 调 login API（成功后浏览器自动保存 JSESSIONID Cookie）
 * 3. 把用户信息写入 Pinia store，其他组件立即感知登录态
 * 4. 按 redirect 参数跳转，或默认回首页
 */
async function handleSubmit()
{
  if (!formRef.value) return

  submitError.value = ''

  // AntD 的 validate() 校验通过时 resolve(表单值)，失败时 reject。
  // 统一折成 boolean，调用方只关心"过没过"
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return

  submitting.value = true
  try
  {
    const res = await login({
      username: form.username,
      password: form.password
    })
    // 把用户信息塞进 store（同步状态，避免再多调一次 /me）
    userStore.setUser(res.data)
    message.success('登录成功')

    // redirect 参数由路由守卫在拦截时塞进来，如 /login?redirect=/publish
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect)
  }
  catch (e)
  {
    // 拦截器已弹 message，这里再把消息留在页面上
    submitError.value = e instanceof Error && e.message
      ? e.message
      : '登录失败，请稍后重试'
  }
  finally
  {
    submitting.value = false
  }
}

/**
 * 组件挂载时：如果从注册页跳过来，query 里带了 username，自动填充
 * 例：/login?username=testuser
 */
onMounted(() =>
{
  const uname = route.query.username as string | undefined
  if (uname)
  {
    form.username = uname
  }
})
</script>

<template>
  <div class="page">
    <div class="auth-shell">
      <div class="brand">
        <span class="brand-mark">逍</span>
        <span class="brand-name">逍遥集市</span>
      </div>

      <div class="card">
        <h2 class="title">欢迎回来</h2>
        <p class="subtitle">登录后即可发布信息、收藏商品、联系卖家</p>

      <!-- a-form：Ant Design 表单
           - :model 绑定数据源，:rules 绑定校验规则
           - layout="vertical" 让 label 显示在输入框上方（对应 Element 的 label-position="top"）
           - @finish：AntD 自己的提交事件 —— 它先校验，全部通过才触发。
             不用 @submit.prevent，因为 a-form 内部已经处理了原生 submit，
             再加一个监听会导致两边都跑一遍 -->
      <a-form
        ref="formRef"
        :model="form"
        :rules="rules"
        layout="vertical"
        size="large"
        @finish="handleSubmit"
      >
        <!-- 登录失败提示（tasks.md T072）：
             放在表单顶部而不是按钮下面 —— 用户视线从输入框往下走，
             第一眼就该看到"为什么没进去" -->
        <a-alert
          v-if="submitError"
          :message="submitError"
          type="error"
          show-icon
          :closable="false"
          class="form-error"
        />

        <!-- name 对应 rules 里的 key（Element 里这个属性叫 prop） -->
        <!-- validate-trigger="blur"：失焦时才校验，别在用户刚敲第一个字符时就飘红 -->
        <a-form-item label="用户名" name="username" validate-trigger="blur">
          <a-input
            v-model:value="form.username"
            placeholder="请输入用户名"
            allow-clear
            autofocus
          />
        </a-form-item>

        <a-form-item label="密码" name="password" validate-trigger="blur">
          <!-- a-input-password：密码框，自带"显示/隐藏"的小眼睛 -->
          <a-input-password
            v-model:value="form.password"
            placeholder="请输入密码"
          />
        </a-form-item>

        <a-button
          type="primary"
          size="large"
          class="submit-btn"
          :loading="submitting"
          html-type="submit"
        >
          登录
        </a-button>

        <div class="footer">
          还没有账号？
          <router-link to="/register" class="link">立即注册</router-link>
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

    /* 背景柔光，避免纯渐变显得单调 */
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
    max-width: 400px;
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
    padding: 36px 32px 30px;
    box-shadow: 0 30px 80px -30px rgba(15, 23, 42, 0.65);

    @include mobile
    {
        padding: 26px 20px 22px;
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
    margin: 0 0 24px;
}

/* 提交按钮全宽（PC/手机都是 100%，方便点击） */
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

/* 错误提示与第一个输入框之间留一点呼吸，
   否则 alert 会贴着"用户名"标签，看起来像它的标题 */
.form-error
{
    margin-bottom: 18px;
}
</style>
