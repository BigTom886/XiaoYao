<script setup lang="ts">
// ref：Vue 3 响应式引用
// reactive：响应式对象包装（用于表单模型，多字段场景比多个 ref 更简洁）
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
// FormInstance / FormRules：Element Plus 的类型定义，能让 TS 提示表单方法和规则字段
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { register } from '@/api/auth'

const router = useRouter()

// —— 表单模型 ——
// reactive 包装的对象所有字段都是响应式的
const form = reactive({
  username: '',
  password: '',
  passwordConfirm: '',
  nickname: '',
  contact: ''
})

// —— 表单引用（用来在提交前调 validate()）——
// ref<FormInstance>()：类型标注，让 formRef.value 有正确的方法提示
const formRef = ref<FormInstance>()

// 是否正在提交（防止连点）
const submitting = ref(false)

/**
 * 自定义校验器：确认密码必须与密码一致
 * Element Plus 校验器约定签名：(rule, value, callback) => void
 *   - value 为空 → 调 callback(new Error(...)) 或直接 callback() 通过
 *   - value 有值但不匹配 → 通过 callback(new Error(...)) 报错
 *   - 校验通过 → callback()
 */
function validatePasswordConfirm(_rule: unknown, value: string, callback: (err?: Error) => void)
{
  if (!value)
  {
    callback(new Error('请再次输入密码'))
  }
  else if (value !== form.password)
  {
    callback(new Error('两次输入的密码不一致'))
  }
  else
  {
    callback()
  }
}

/**
 * 校验规则
 * 前端规则和后端 RegisterRequest DTO 上的注解完全对应，
 * 一处提示 = 提前反馈；另一处（服务端）= 安全底线
 */
const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名长度必须在 3-20 个字符之间', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '用户名只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[a-zA-Z])(?=.*\d).{8,}$/,
      message: '密码至少 8 位，且必须同时包含字母和数字',
      trigger: 'blur'
    }
  ],
  passwordConfirm: [
    { validator: validatePasswordConfirm, trigger: 'blur' }
  ],
  nickname: [
    { max: 20, message: '昵称最多 20 个字符', trigger: 'blur' }
  ],
  contact: [
    { max: 50, message: '联系方式最多 50 个字符', trigger: 'blur' }
  ]
}

/**
 * 提交表单
 * 1. 触发所有字段的校验，任一失败则终止
 * 2. 调 API 注册
 * 3. 成功跳登录页；失败提示已在 axios 响应拦截器统一弹出
 */
async function handleSubmit()
{
  if (!formRef.value) return

  // validate 返回 Promise<boolean>；不通过会 reject，用 catch 忽略即可
  const valid = await formRef.value.validate().catch(() => false)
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
    ElMessage.success('注册成功，请登录')
    // 跳登录页，并把用户名带过去（登录页可以自动填充）
    router.push({ path: '/login', query: { username: form.username } })
  }
  catch
  {
    // 拦截器已弹 message，这里不重复提示
  }
  finally
  {
    submitting.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="card">
      <h2 class="title">注册逍遥集市账号</h2>

      <!-- el-form：Element Plus 表单容器；:model 绑定数据，:rules 绑定校验规则 -->
      <!-- ref="formRef" 是模板引用，会赋值给 <script> 里同名的 ref 变量 -->
      <!-- label-position="top" 让 label 显示在输入框上方，移动端更友好 -->
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @submit.prevent="handleSubmit"
      >
        <!-- prop 属性对应 rules 里的 key，Element Plus 据此绑定校验规则 -->
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="3-20 位字母/数字/下划线"
            clearable
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="≥8 位，字母 + 数字"
            show-password
          />
        </el-form-item>

        <el-form-item label="确认密码" prop="passwordConfirm">
          <el-input
            v-model="form.passwordConfirm"
            type="password"
            placeholder="再次输入密码"
            show-password
          />
        </el-form-item>

        <el-form-item label="昵称（选填）" prop="nickname">
          <el-input
            v-model="form.nickname"
            placeholder="留空则默认使用用户名"
            clearable
          />
        </el-form-item>

        <el-form-item label="联系方式（选填）" prop="contact">
          <el-input
            v-model="form.contact"
            placeholder="QQ / 微信 / 手机等，用于联系交易"
            clearable
          />
        </el-form-item>

        <el-button
          type="primary"
          size="large"
          class="submit-btn"
          :loading="submitting"
          native-type="submit"
        >
          注册
        </el-button>

        <div class="footer">
          已有账号？
          <router-link to="/login" class="link">直接登录</router-link>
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
    /* PC：卡片最大 440px（比登录页宽，字段多）；手机：宽度自适应 padding 内区域 */
    max-width: 440px;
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
