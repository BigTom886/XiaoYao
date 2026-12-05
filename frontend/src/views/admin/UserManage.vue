<script setup lang="ts">
// 管理后台 - 用户管理
// 分页查看平台用户，支持按用户名/昵称、状态、角色筛选，
// 以及启用/禁用账号、重置密码、跳转查看该用户发布的信息

import { ref, reactive, watch, onMounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { SearchOutlined } from '@ant-design/icons-vue'
import {
  fetchAdminUsers,
  updateUserStatus,
  resetUserPassword,
  type AdminUser,
  type AdminUserQuery
} from '@/api/admin'
import { useUserStore } from '@/stores/user'
import { confirmDialog } from '@/utils/confirm'

const router = useRouter()
const userStore = useUserStore()

// —— 数据 ——
const users = ref<AdminUser[]>([])
const loading = ref(false)

// —— 筛选 ——
// undefined 表示"不筛"，下拉选项用它标记"全部"
const filters = ref<AdminUserQuery>({
  keyword: undefined,
  status: undefined,
  role: undefined
})

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(20)
const total = ref(0)

/**
 * 表格列定义
 * AntD 的 a-table 用 columns 数组 + #bodyCell 插槽自定义单元格
 */
const columns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 80 },
  { title: '用户名', dataIndex: 'username', key: 'username', width: 130 },
  { title: '昵称', dataIndex: 'nickname', key: 'nickname', width: 130, ellipsis: true },
  { title: '联系方式', dataIndex: 'contact', key: 'contact', width: 150, ellipsis: true },
  { title: '角色', key: 'role', width: 100 },
  { title: '状态', key: 'status', width: 100 },
  { title: '最后登录', key: 'lastLoginTime', width: 160 },
  { title: '注册时间', key: 'createTime', width: 160 },
  { title: '操作', key: 'actions', width: 260, fixed: 'right' as const }
]

/**
 * 角色展示配置
 */
function roleInfo(role: number): { label: string; color: string }
{
  return role === 1
    ? { label: '管理员', color: 'red' }
    : { label: '普通用户', color: 'blue' }
}

/**
 * 用户状态展示配置
 *
 * 注意：用户状态只有 0（禁用）/ 1（正常），
 * 与 listing 的 0（已删除）/ 1（正常）/ 2（已隐藏）不是同一套语义，不能复用
 */
function statusInfo(status: number): { label: string; color: string }
{
  return status === 1
    ? { label: '正常', color: 'green' }
    : { label: '已禁用', color: 'red' }
}

/**
 * 展示名：昵称优先，为空时回退到用户名
 * 与后端 UserService.displayName 的兜底规则保持一致
 */
function displayName(user: AdminUser): string
{
  return user.nickname && user.nickname.trim() ? user.nickname : user.username
}

/**
 * 时间格式化；从未登录过时显示占位符
 */
function formatTime(t: string | null | undefined): string
{
  if (!t) return '—'
  const d = new Date(t)
  if (Number.isNaN(d.getTime())) return '—'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * 分页器右侧的总条数文案
 */
function totalText(totalCount: number): string
{
  return `共 ${totalCount} 条`
}

/**
 * 是否是当前登录的管理员自己
 * 自己的行不允许禁用（后端也会拦，这里只是提前禁用按钮）
 */
function isSelf(user: AdminUser): boolean
{
  return userStore.user?.id === user.id
}

/**
 * 拉取当前页数据
 * 筛选条件里的 undefined 字段 axios 会自动跳过
 */
async function loadUsers()
{
  loading.value = true
  try
  {
    const res = await fetchAdminUsers({
      ...filters.value,
      keyword: filters.value.keyword?.trim() || undefined,
      page: currentPage.value,
      size: pageSize.value
    })
    users.value = res.data.records
    total.value = res.data.total
  }
  catch
  {
    users.value = []
    total.value = 0
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 应用筛选：从第 1 页重新拉数据
 */
function applyFilter()
{
  currentPage.value = 1
  loadUsers()
}

/**
 * 重置筛选
 */
function resetFilter()
{
  filters.value = {
    keyword: undefined,
    status: undefined,
    role: undefined
  }
  applyFilter()
}

/**
 * 表格分页变化
 */
function handleTableChange(pagination: { current?: number; pageSize?: number })
{
  if (pagination.pageSize && pagination.pageSize !== pageSize.value)
  {
    pageSize.value = pagination.pageSize
    currentPage.value = 1
  }
  else
  {
    currentPage.value = pagination.current ?? 1
  }
  loadUsers()
}

/**
 * 查看该用户发布的信息：跳到信息管理页并按 userId 筛选
 * ListingManage 会读取 URL 上的 query，自动套用筛选条件
 */
function goUserListings(user: AdminUser)
{
  router.push({ path: '/admin/listings', query: { userId: String(user.id) } })
}

/**
 * 启用 / 禁用
 * 禁用是危险操作，用红色确认按钮；启用则用普通确认
 */
async function handleToggleStatus(user: AdminUser)
{
  const nextStatus = user.status === 1 ? 0 : 1
  const disabling = nextStatus === 0

  const confirmed = await confirmDialog(
    disabling
      ? `确定禁用用户「${displayName(user)}」吗？禁用后该用户将无法再登录，但其已登录的会话仍然有效。`
      : `确定启用用户「${displayName(user)}」吗？启用后该用户可以重新登录。`,
    disabling
      ? { title: '禁用确认', okText: '确定禁用', danger: true }
      : { title: '启用确认', okText: '确定启用' }
  )
  if (!confirmed) return

  try
  {
    await updateUserStatus(user.id, nextStatus)
    message.success(disabling ? '已禁用' : '已启用')
    // 重新拉取而不是本地改值：当前可能正按状态筛选，本地改完会出现
    // "筛选条件是正常，但列表里混着一条已禁用"的矛盾
    await loadUsers()
  }
  catch { /* 拦截器已处理 */ }
}

// —— 重置密码弹窗 ——
const resetOpen = ref(false)
const resetTarget = ref<AdminUser | null>(null)
const resetSubmitting = ref(false)
const resetError = ref('')
const resetFormRef = ref<FormInstance>()
const resetForm = reactive({
  newPassword: '',
  confirmPassword: ''
})

/**
 * 新密码校验：与后端 AdminResetPasswordRequest 的规则保持一致
 */
function validateNewPassword(_rule: unknown, value: string): Promise<void>
{
  if (!value)
  {
    return Promise.reject(new Error('请输入新密码'))
  }
  if (!/^(?=.*[a-zA-Z])(?=.*\d).{8,}$/.test(value))
  {
    return Promise.reject(new Error('新密码至少 8 位，且必须同时包含字母和数字'))
  }
  return Promise.resolve()
}

/**
 * 确认密码校验：只在前端做，后端没有这个字段
 */
function validateConfirmPassword(_rule: unknown, value: string): Promise<void>
{
  if (!value)
  {
    return Promise.reject(new Error('请再次输入新密码'))
  }
  if (value !== resetForm.newPassword)
  {
    return Promise.reject(new Error('两次输入的新密码不一致'))
  }
  return Promise.resolve()
}

const resetRules = {
  newPassword: [{ validator: validateNewPassword }],
  confirmPassword: [{ validator: validateConfirmPassword }]
}

/**
 * 关闭弹窗时把表单恢复干净，下次打开不会看到上次的输入和红字
 */
function clearResetForm()
{
  resetForm.newPassword = ''
  resetForm.confirmPassword = ''
  resetError.value = ''
  resetFormRef.value?.clearValidate()
}

watch(resetOpen, (open) =>
{
  if (!open)
  {
    clearResetForm()
  }
})

/**
 * 打开重置密码弹窗
 * 不能重置自己的密码 —— 自己改密码应走「修改密码」，那里要求验证原密码
 */
function openResetPassword(user: AdminUser)
{
  resetTarget.value = user
  resetError.value = ''
  resetOpen.value = true
  // 弹窗内容首次渲染后才能拿到表单实例
  nextTick(() => resetFormRef.value?.clearValidate())
}

/**
 * 提交重置密码
 */
async function handleResetSubmit()
{
  if (!resetFormRef.value || !resetTarget.value) return

  const valid = await resetFormRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return

  resetSubmitting.value = true
  resetError.value = ''
  try
  {
    await resetUserPassword(resetTarget.value.id, resetForm.newPassword)
    message.success('密码已重置')
    resetOpen.value = false
  }
  catch (e)
  {
    // 拦截器已弹过 toast，这里把原因留在弹窗里，避免"闪一下就没了"
    resetError.value = e instanceof Error && e.message
      ? e.message
      : '重置失败，请稍后重试'
  }
  finally
  {
    resetSubmitting.value = false
  }
}

onMounted(loadUsers)
</script>

<template>
  <div class="user-manage">
    <h2 class="page-title">用户管理</h2>

    <!-- —— 筛选栏 —— -->
    <div class="filter-bar">
      <a-select
        v-model:value="filters.status"
        placeholder="状态"
        allow-clear
        style="width: 120px"
      >
        <a-select-option :value="1">正常</a-select-option>
        <a-select-option :value="0">已禁用</a-select-option>
      </a-select>

      <a-select
        v-model:value="filters.role"
        placeholder="角色"
        allow-clear
        style="width: 130px"
      >
        <a-select-option :value="0">普通用户</a-select-option>
        <a-select-option :value="1">管理员</a-select-option>
      </a-select>

      <a-input
        v-model:value="filters.keyword"
        placeholder="搜索用户名或昵称"
        allow-clear
        style="width: 240px"
        @press-enter="applyFilter"
      />

      <a-button type="primary" @click="applyFilter">
        <template #icon><SearchOutlined /></template>
        搜索
      </a-button>
      <a-button @click="resetFilter">重置</a-button>
    </div>

    <!-- —— 数据表格 —— -->
    <a-table
      class="table"
      :columns="columns"
      :data-source="users"
      :loading="loading"
      :pagination="{
        current: currentPage,
        pageSize,
        total,
        showSizeChanger: true,
        pageSizeOptions: ['10', '20', '50', '100'],
        showQuickJumper: true,
        showTotal: totalText
      }"
      :row-key="(record: AdminUser) => record.id"
      :locale="{ emptyText: '暂无数据' }"
      :scroll="{ x: 1400 }"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <!-- 角色 -->
        <template v-if="column.key === 'role'">
          <a-tag :color="roleInfo(record.role).color">
            {{ roleInfo(record.role).label }}
          </a-tag>
        </template>

        <!-- 状态 -->
        <template v-else-if="column.key === 'status'">
          <a-tag :color="statusInfo(record.status).color">
            {{ statusInfo(record.status).label }}
          </a-tag>
        </template>

        <!-- 最后登录 -->
        <template v-else-if="column.key === 'lastLoginTime'">
          <span class="time-cell">{{ formatTime(record.lastLoginTime) }}</span>
        </template>

        <!-- 注册时间 -->
        <template v-else-if="column.key === 'createTime'">
          <span class="time-cell">{{ formatTime(record.createTime) }}</span>
        </template>

        <!-- 操作 -->
        <template v-else-if="column.key === 'actions'">
          <a-button size="small" @click="goUserListings(record)">查看信息</a-button>

          <!-- 自己的账号：不允许禁用/重置，只给一句提示 -->
          <span v-if="isSelf(record)" class="self-hint">当前账号</span>

          <template v-else>
            <a-button
              size="small"
              :type="record.status === 1 ? 'dashed' : 'default'"
              :danger="record.status === 1"
              class="action-gap"
              @click="handleToggleStatus(record)"
            >
              {{ record.status === 1 ? '禁用' : '启用' }}
            </a-button>
            <a-button
              size="small"
              class="action-gap"
              @click="openResetPassword(record)"
            >
              重置密码
            </a-button>
          </template>
        </template>
      </template>
    </a-table>

    <!-- —— 重置密码弹窗 —— -->
    <a-modal
      :open="resetOpen"
      title="重置密码"
      :width="440"
      :mask-closable="false"
      :footer="null"
      @cancel="resetOpen = false"
    >
      <a-alert
        type="warning"
        show-icon
        :closable="false"
        class="reset-hint"
        :message="resetTarget ? `正在重置「${displayName(resetTarget)}」的密码` : ''"
        description="重置后请通过安全渠道告知用户新密码。该用户已登录的会话仍然有效，直到自然过期。"
      />

      <a-form
        ref="resetFormRef"
        :model="resetForm"
        :rules="resetRules"
        layout="vertical"
      >
        <a-form-item label="新密码" name="newPassword" validate-trigger="blur">
          <a-input-password
            v-model:value="resetForm.newPassword"
            placeholder="≥8 位，字母 + 数字"
            autocomplete="new-password"
          />
        </a-form-item>

        <a-form-item label="确认新密码" name="confirmPassword" validate-trigger="blur">
          <a-input-password
            v-model:value="resetForm.confirmPassword"
            placeholder="再次输入新密码"
            autocomplete="new-password"
          />
        </a-form-item>

        <a-alert
          v-if="resetError"
          :message="resetError"
          type="error"
          show-icon
          :closable="false"
          class="form-error"
        />

        <div class="modal-footer">
          <a-button @click="resetOpen = false">取消</a-button>
          <a-button type="primary" :loading="resetSubmitting" @click="handleResetSubmit">
            确认重置
          </a-button>
        </div>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.user-manage
{
  min-height: 400px;
}

.page-title
{
  margin: 0 0 22px;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}

.filter-bar
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  padding: 16px;
  border-radius: var(--radius-lg);
  margin-bottom: 16px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  box-shadow: var(--shadow-xs);
}

.table
{
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  overflow: hidden;
  background: #fff;
}

.action-gap
{
  margin-left: 8px;
}

.time-cell
{
  color: var(--text-secondary);
  font-size: 12px;
}

/* 自己的账号：操作列里不显示按钮，只留一句说明 */
.self-hint
{
  margin-left: 8px;
  color: var(--text-secondary);
  font-size: 12px;
}

.reset-hint
{
  margin-bottom: 16px;
}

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

@media (max-width: 767px)
{
  .filter-bar
  {
    padding: 12px;
    gap: 8px;
  }
  .filter-bar :deep(.ant-select),
  .filter-bar :deep(.ant-input)
  {
    width: 100% !important;
  }
}
</style>
