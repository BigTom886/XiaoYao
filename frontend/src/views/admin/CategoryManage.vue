<script setup lang="ts">
// 管理后台 - 分类管理
// 分类不多（v1 预计 10-20 个），不做分页，一次全拉

import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  fetchAllCategories,
  createCategory,
  updateCategory,
  deleteCategory,
  type CategoryPayload
} from '@/api/admin'
import type { Category } from '@/api/listing'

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
 * 表单模型
 * reactive 而不是 ref：Element Plus 表单需要一个对象引用来做双向绑定和校验
 */
const form = reactive<CategoryPayload>({
  name: '',
  icon: '',
  sortOrder: 0
})

/**
 * 表单校验规则
 * 与后端 CategoryRequest 上的注解保持语义一致
 */
const rules: FormRules<CategoryPayload> = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { min: 1, max: 32, message: '名称长度必须在 1-32 个字符', trigger: 'blur' }
  ],
  icon: [
    { max: 128, message: '图标最多 128 个字符', trigger: 'blur' }
  ],
  sortOrder: [
    { type: 'number', min: 0, max: 9999, message: '排序权重范围 0-9999', trigger: 'blur' }
  ]
}

// FormInstance：Element Plus 表单实例类型，用来调 validate/resetFields 等方法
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
  // resetFields 也会清空校验状态；用 nextTick 等 DOM 更新后再调更保险
  formRef.value?.clearValidate()
}

/**
 * 打开"新建分类"对话框
 */
function openCreate()
{
  dialogMode.value = 'create'
  resetForm()
  dialogVisible.value = true
}

/**
 * 打开"编辑分类"对话框，用当前行数据填充表单
 */
function openEdit(row: Category)
{
  dialogMode.value = 'edit'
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

  // el-form 的 validate 返回 Promise，通过则 resolve，否则 reject
  try
  {
    await formRef.value.validate()
  }
  catch
  {
    // 校验失败时 element 会在字段下显示红字提示，这里静默返回
    return
  }

  submitLoading.value = true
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
      ElMessage.success('创建成功')
    }
    else
    {
      await updateCategory(editingId.value!, payload)
      ElMessage.success('更新成功')
    }
    dialogVisible.value = false
    await loadCategories()
  }
  catch { /* 拦截器已处理，如"名称已存在"这种 400 */ }
  finally { submitLoading.value = false }
}

/**
 * 删除分类
 * 有活跃 listing 引用时后端会返回 400 + 提示消息，拦截器统一弹出
 */
async function handleDelete(row: Category)
{
  try
  {
    await ElMessageBox.confirm(
      `确定删除分类"${row.name}"吗？删除后该分类将不再出现在公开筛选中；如果还有信息在使用它，会被后端阻止。`,
      '删除确认',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning',
        confirmButtonClass: 'el-button--danger'
      }
    )
  }
  catch { return }

  try
  {
    await deleteCategory(row.id)
    ElMessage.success('已删除')
    await loadCategories()
  }
  catch { /* 拦截器负责弹 400 提示（如"该分类下还有 3 条活跃信息"） */ }
}

/**
 * 状态展示
 */
function statusInfo(status: number): { label: string; type: 'success' | 'info' }
{
  return status === 1
    ? { label: '正常', type: 'success' }
    : { label: '已禁用', type: 'info' }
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

onMounted(loadCategories)
</script>

<template>
  <div class="category-manage">
    <div class="header-row">
      <h2 class="page-title">分类管理</h2>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        新建分类
      </el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="categories"
      stripe
      class="table"
      empty-text="暂无分类"
    >
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column prop="icon" label="图标" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="icon-cell">{{ row.icon || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="100" sortable />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusInfo(row.status).type" size="small">
            {{ statusInfo(row.status).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="160">
        <template #default="{ row }">
          <span class="time-cell">{{ formatTime(row.createTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" type="danger" plain @click="handleDelete(row)">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- —— 新建/编辑对话框 —— -->
    <!-- el-dialog：Element Plus 弹窗
         - v-model 双向绑定显示状态
         - :title 动态切换（新建/编辑）
         - :close-on-click-modal="false" 防止点遮罩误关（重要：避免用户填了半天被误关） -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新建分类' : '编辑分类'"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="80px"
        @submit.prevent="handleSubmit"
      >
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="如：装备、账号、宠物" maxlength="32" show-word-limit />
        </el-form-item>
        <el-form-item label="图标" prop="icon">
          <el-input v-model="form.icon" placeholder="图标 URL 或 CSS 类名（可选）" maxlength="128" />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <!-- el-input-number：数字输入框，带 +/- 按钮
               :min :max 限制范围；controls-position 决定按钮布局 -->
          <el-input-number
            v-model="form.sortOrder"
            :min="0"
            :max="9999"
            controls-position="right"
          />
          <span class="hint">数字越小越靠前</span>
        </el-form-item>
      </el-form>

      <!-- #footer 是 el-dialog 的具名插槽，放置操作按钮 -->
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">
          {{ dialogMode === 'create' ? '创建' : '保存' }}
        </el-button>
      </template>
    </el-dialog>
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
  margin-bottom: 20px;
}

.page-title
{
  margin: 0;
  font-size: 22px;
  color: #303133;
}

.table
{
  border-radius: 8px;
  overflow: hidden;
}

.icon-cell
{
  color: #606266;
  font-family: 'Consolas', 'Monaco', monospace;
  font-size: 13px;
}

.time-cell
{
  color: #909399;
  font-size: 12px;
}

.hint
{
  margin-left: 12px;
  color: #909399;
  font-size: 12px;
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
