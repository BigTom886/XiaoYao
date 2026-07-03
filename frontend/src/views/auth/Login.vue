<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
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
const submitting = ref(false)

/**
 * 登录规则相对宽松：只校验非空
 *   - 用户名长度/字符规则不在登录时校验（历史用户可能有旧规则）
 *   - 密码复杂度也不校验（同理，让服务端返回统一的"用户名或密码错误"更安全）
 */
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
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
  const valid = await formRef.value.validate().catch(() => false)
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
    ElMessage.success('登录成功')

    // redirect 参数由路由守卫在拦截时塞进来，如 /login?redirect=/publish
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect)
  }
  catch
  {
    // 拦截器已弹 message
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
    <div class="card">
      <h2 class="title">登录逍遥集市</h2>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @submit.prevent="handleSubmit"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            clearable
            autofocus
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            show-password
          />
        </el-form-item>

        <el-button
          type="primary"
          size="large"
          class="submit-btn"
          :loading="submitting"
          native-type="submit"
        >
          登录
        </el-button>

        <div class="footer">
          还没有账号？
          <router-link to="/register" class="link">立即注册</router-link>
          <span class="sep">·</span>
          <router-link to="/" class="link">返回首页</router-link>
        </div>
      </el-form>
    </div>
  </div>
</template>

<style scoped lang="scss">
// @use：SCSS 模块导入，把 responsive.scss 里的 mixin 引入本作用域
@use "@/assets/styles/responsive" as *;

.page
{
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 20px;
    background: linear-gradient(135deg, #e0f2fe 0%, var(--bg-page) 100%);
}

.card
{
    width: 100%;
    /* PC：卡片最大 400px 居中；手机（<768px）：宽度自适应 padding 内区域 */
    max-width: 400px;
    background: var(--bg-card);
    border-radius: var(--radius-lg);
    padding: 32px;
    box-shadow: var(--shadow-md);

    @include mobile
    {
        padding: 20px;
        border-radius: var(--radius-md);
    }
}

.title
{
    text-align: center;
    color: var(--text-primary);
    margin-bottom: 24px;
    font-size: 22px;

    @include mobile
    {
        font-size: 18px;
    }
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
</style>
