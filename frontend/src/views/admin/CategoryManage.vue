<script setup lang="ts">
// 管理后台 - 分类管理
// 分类不多（v1 预计 10-20 个），不做分页，一次全拉

import { ref, reactive, onMounted } from 'vue'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import {
  fetchAllCategories,
  createCategory,
  updateCategory,
  deleteCategory,
  type CategoryPayload
} from '@/api/admin'
import type { Category } from '@/api/listing'
import { confirmDialog } from '@/utils/confirm'

// —— 列表数据 ——
const categories = ref<Category[]>([])
const loading = ref(false)

/**
 * 拉取全部分类（含被禁用的）
 * v1 分类量小（10~20 个），无需分页
 */
async function loadCategories()
{
  loading.value = true
  try
  {
    const res = await fetchAllCategories()
    categories.value = res.data
  }
  catch { /* 拦截器已处理 */ }
  finally { loading.value = false }
}

// —— 新建/编辑对话框 ——
// dialogVisible: 是否显示
// dialogMode: 'create' 或 'edit'，决定标题和提交行为
// editingId: 编辑模式下的分类 id
const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref<number | null>(null)
const submitLoading = ref(false)

/**
 * 保存失败的常驻提示（tasks.md T072）
 * 打开对话框时清空，避免上一次的错误带到下一次操作上
 */
const submitError = ref('')

/**
 * 表单模型
 * reactive 而不是 ref：AntD 的表单同样需要一个对象引用来做双向绑定和校验
 */
const form = reactive<CategoryPayload>({
  name: '',
  icon: '',
  sortOrder: 0
})

/**
 * 表单校验规则
 * 与后端 CategoryRequest 上的注解保持语义一致
 *
 * 注意 AntD 的规则里没有 trigger —— 触发时机由 Form.Item 的 validate-trigger 决定
 */
const rules = {
  name: [
    { required: true, message: '请输入分类名称' },
    { min: 1, max: 32, message: '名称长度必须在 1-32 个字符' }
  ],
  icon: [
    { max: 128, message: '图标最多 128 个字符' }
  ],
  sortOrder: [
    { type: 'number' as const, min: 0, max: 9999, message: '排序权重范围 0-9999' }
  ]
}

// FormInstance：AntD 表单实例类型，用来调 validate/clearValidate 等方法
const formRef = ref<FormInstance | null>(null)

/**
 * 重置表单为默认值
 * 每次开对话框前调，避免残留上次的数据
 */
function resetForm()
{
  form.name = ''
  form.icon = ''
  form.sortOrder = 0
  editingId.value = null
  // clearValidate 清掉上一次的红字提示
  formRef.value?.clearValidate()
}

/**
 * 打开"新建分类"对话框
 */
function openCreate()
{
  dialogMode.value = 'create'
  submitError.value = ''
  resetForm()
  dialogVisible.value = true
}

/**
 * 打开"编辑分类"对话框，用当前行数据填充表单
 */
function openEdit(row: Category)
{
  dialogMode.value = 'edit'
  submitError.value = ''
  editingId.value = row.id
  form.name = row.name
  form.icon = row.icon ?? ''
  form.sortOrder = row.sortOrder ?? 0
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

/**
 * 提交表单：校验 → 调 API → 关闭对话框 → 刷新列表
 */
async function handleSubmit()
{
  if (!formRef.value) return

  // AntD 的 validate() 通过时 resolve，失败时 reject
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid)
  {
    // 校验失败时 AntD 会在字段下显示红字提示，这里静默返回
    return
  }

  submitLoading.value = true
  submitError.value = ''
  try
  {
    const payload: CategoryPayload = {
      name: form.name.trim(),
      icon: form.icon?.trim() || null,
      sortOrder: form.sortOrder ?? 0
    }
    if (dialogMode.value === 'create')
    {
      await createCategory(payload)
      message.success('创建成功')
    }
    else
    {
      await updateCategory(editingId.value!, payload)
      message.success('更新成功')
    }
    dialogVisible.value = false
    await loadCategories()
  }
  catch (e)
  {
    // 拦截器已经把消息弹出来了，这里再显示一次的原因（tasks.md T072）：
    // 对话框里的 toast 常常被遮罩盖住，"名称已存在"这种错误
    // 如果没留在对话框里，用户会以为是自己点错了按钮
    submitError.value = e instanceof Error && e.message
      ? e.message
      : '保存失败，请稍后重试'
  }
  finally { submitLoading.value = false }
}

/**
 * 删除分类
 * 有活跃 listing 引用时后端会返回 400 + 提示消息，拦截器统一弹出
 */
async function handleDelete(row: Category)
{
  const confirmed = await confirmDialog(
    `确定删除分类"${row.name}"吗？删除后该分类将不再出现在公开筛选中；如果还有信息在使用它，会被后端阻止。`,
    { title: '删除确认', okText: '确定删除', danger: true }
  )
  if (!confirmed) return

  try
  {
    await deleteCategory(row.id)
    message.success('已删除')
    await loadCategories()
  }
  catch { /* 拦截器负责弹 400 提示（如"该分类下还有 3 条活跃信息"） */ }
}

/**
 * 状态展示
 */
function statusInfo(status: number): { label: string; color: string }
{
  return status === 1
    ? { label: '正常', color: 'green' }
    : { label: '已禁用', color: 'default' }
}

/**
 * 时间格式化
 */
function formatTime(t: string): string
{
  if (!t) return ''
  const d = new Date(t)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * 表格列定义
 */
const columns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 80 },
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: '图标', key: 'icon' },
  { title: '排序', dataIndex: 'sortOrder', key: 'sortOrder', width: 100 },
  { title: '状态', key: 'status', width: 100 },
  { title: '创建时间', key: 'createTime', width: 160 },
  { title: '操作', key: 'actions', width: 180, fixed: 'right' as const }
]

onMounted(loadCategories)
</script>

<template>
  <div class="category-manage">
    <div class="header-row">
      <h2 class="page-title">分类管理</h2>
      <a-button type="primary" @click="openCreate">
        <template #icon><PlusOutlined /></template>
        新建分类
      </a-button>
    </div>

    <a-table
      class="table"
      :columns="columns"
      :data-source="categories"
      :loading="loading"
      :pagination="false"
      :row-key="(record: Category) => record.id"
      :locale="{ emptyText: '暂无分类' }"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'icon'">
          <span class="icon-cell">{{ record.icon || '—' }}</span>
        </template>

        <template v-else-if="column.key === 'status'">
          <a-tag :color="statusInfo(record.status).color">
            {{ statusInfo(record.status).label }}
          </a-tag>
        </template>

        <template v-else-if="column.key === 'createTime'">
          <span class="time-cell">{{ formatTime(record.createTime) }}</span>
        </template>

        <template v-else-if="column.key === 'actions'">
          <a-button size="small" @click="openEdit(record)">编辑</a-button>
          <a-button size="small" danger class="action-gap" @click="handleDelete(record)">
            删除
          </a-button>
        </template>
      </template>
    </a-table>

    <!-- —— 新建/编辑对话框 ——
         - v-model:open 双向绑定显示状态（v4 用 open，不是 visible）
         - :mask-closable="false" 防止点遮罩误关（避免用户填了半天被误关）
         - :footer="null" + 自己画按钮，原因见下 -->

    <!-- 为什么不用 a-modal 自带的 @ok：
         AntD 的约定是"onOk 返回 Promise 就在 resolve 后自动关闭弹窗"。
         我们的 handleSubmit 是 async 函数，校验失败时 return 也是一个
         resolve —— 结果是"表单填错了点保存，弹窗照样关掉、数据全没了"。
         自绘 footer 之后，关闭时机完全由 submitSuccess 决定，不会有歧义。 -->
    <a-modal
      v-model:open="dialogVisible"
      :title="dialogMode === 'create' ? '新建分类' : '编辑分类'"
      :width="480"
      :mask-closable="false"
      :footer="null"
    >
      <a-form
        ref="formRef"
        :model="form"
        :rules="rules"
        layout="horizontal"
        :label-col="{ style: { width: '80px' } }"
      >
        <!-- name 对应 rules 里的 key（Element 里这个属性叫 prop） -->
        <a-form-item label="名称" name="name" validate-trigger="blur">
          <a-input
            v-model:value="form.name"
            placeholder="如：装备、账号、宠物"
            :maxlength="32"
            show-count
          />
        </a-form-item>
        <a-form-item label="图标" name="icon" validate-trigger="blur">
          <a-input
            v-model:value="form.icon"
            placeholder="图标 URL 或 CSS 类名（可选）"
            :maxlength="128"
          />
        </a-form-item>
        <a-form-item label="排序" name="sortOrder">
          <a-input-number
            v-model:value="form.sortOrder"
            :min="0"
            :max="9999"
          />
          <span class="hint">数字越小越靠前</span>
        </a-form-item>

        <!-- 保存失败的常驻提示（tasks.md T072） -->
        <a-form-item v-if="submitError">
          <a-alert
            :message="submitError"
            type="error"
            :closable="true"
            show-icon
            @close="submitError = ''"
          />
        </a-form-item>
      </a-form>

      <!-- 底部按钮区：和 AntD 默认 footer 保持一样的右对齐排布 -->
      <div class="modal-footer">
        <a-button @click="dialogVisible = false">取消</a-button>
        <a-button type="primary" :loading="submitLoading" @click="handleSubmit">
          {{ dialogMode === 'create' ? '创建' : '保存' }}
        </a-button>
      </div>
    </a-modal>
  </div>
</template>

<style scoped>
.category-manage
{
  min-height: 400px;
}

.header-row
{
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 22px;
  gap: 12px;
}

.page-title
{
  margin: 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}

.table
{
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  overflow: hidden;
  background: #fff;
}

.icon-cell
{
  color: var(--text-regular);
  font-family: 'Consolas', 'Monaco', monospace;
  font-size: 13px;
}

.time-cell
{
  color: var(--text-secondary);
  font-size: 12px;
}

.hint
{
  margin-left: 12px;
  color: var(--text-secondary);
  font-size: 12px;
}

/* 操作列里两个按钮之间的间距 */
.action-gap
{
  margin-left: 8px;
}

/* 自绘的对话框底部按钮区：右对齐、按钮之间留 8px */
.modal-footer
{
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 24px;
}

@media (max-width: 767px)
{
  .header-row
  {
    flex-wrap: wrap;
    gap: 12px;
  }
}
</style>
