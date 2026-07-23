<script setup lang="ts">
// <script setup lang="ts">：Vue 3 单文件组件的组合式 API 写法
//   - setup：编译时自动展开为 setup() 函数，无需手动 return
//   - lang="ts"：使用 TypeScript 编写脚本

// ref：把普通值包装成响应式引用，模板中会自动 .value 解包
// reactive：把整个对象变成响应式（这里我们用 ref 就够了）
// onMounted：Vue 生命周期钩子，组件挂载到 DOM 后执行一次
// onUnmounted：组件卸载前执行一次（用来清理 resize 监听）
// computed：由其他响应式数据派生的计算值
import { ref, computed, onMounted, onUnmounted } from 'vue'
// useRouter：组合式 API 里获取 router 实例（用于代码里跳转页面）
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  fetchCategories,
  fetchListings,
  type Category,
  type Listing
} from '@/api/listing'
// 引入刚抽出的卡片子组件（<script setup> 中直接 import 就能在模板里用）
import ListingCard from '@/components/ListingCard.vue'

const router = useRouter()

// —— 筛选条件（都是响应式的）——
const keyword = ref('')                 // 搜索关键词
// 用 0 作为"全部"的 sentinel（不用 null 是因为 Element Plus 2.5 的 el-radio-button
// 遇到 :value="null" 会 fallback 到 label prop，进而触发 "label act as value" 的过期警告）
const activeType = ref<number>(0)              // 0=全部, 1=售卖, 2=求购
const activeCategoryId = ref<number>(0)        // 0=全部分类, 其他=分类 id（分类 id 从 1 开始，0 不会冲突）

// —— 分页 ——
const currentPage = ref(1)
const pageSize = ref(12)
const total = ref(0)

// —— 数据 ——
const categories = ref<Category[]>([])
const listings = ref<Listing[]>([])
const loading = ref(false)

// —— 响应式屏幕宽度（用来给分页器切换布局）——
// window.innerWidth 只是初值；后面用 resize 监听更新
const windowWidth = ref(window.innerWidth)
function onResize()
{
  windowWidth.value = window.innerWidth
}

/**
 * computed 计算属性：根据屏幕宽度返回分页器的 layout 字符串
 *   - 手机 (<768px)：只留"上一页/页码/下一页"，避免溢出
 *   - 其他：保留 total 和跳页
 * 依赖 windowWidth，值变化时自动重新计算
 */
const paginationLayout = computed(() =>
{
  return windowWidth.value < 768
    ? 'prev, pager, next'
    : 'prev, pager, next, jumper, total'
})

/**
 * 拉取分类列表（页面初始化时调用一次即可）
 */
async function loadCategories()
{
  try
  {
    const res = await fetchCategories()
    categories.value = res.data
  }
  catch (e)
  {
    // 拦截器已经弹过错误提示，这里不再重复
  }
}

/**
 * 拉取信息列表（根据当前筛选条件）
 */
async function loadListings()
{
  loading.value = true
  try
  {
    const res = await fetchListings({
      // 0 → undefined（axios 会自动跳过 undefined 参数，不拼进 URL）
      type: activeType.value || undefined,
      categoryId: activeCategoryId.value || undefined,
      keyword: keyword.value.trim() || undefined,
      page: currentPage.value,
      size: pageSize.value
    })
    listings.value = res.data.records
    total.value = res.data.total
  }
  catch (e)
  {
    listings.value = []
    total.value = 0
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 搜索/切换条件：都从第 1 页开始
 */
function handleSearch()
{
  currentPage.value = 1
  loadListings()
}

/**
 * 分页切换
 */
function handlePageChange(p: number)
{
  currentPage.value = p
  loadListings()
  // 滚动回顶部，方便查看新的一页
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

/**
 * 点击卡片跳转到详情页
 */
function goDetail(id: number)
{
  router.push(`/listing/${id}`)
}

/**
 * 通过分类 id 查找分类名（避免每张卡片都循环查）
 */
function getCategoryName(id: number): string
{
  return categories.value.find(c => c.id === id)?.name || '未分类'
}

// 组件挂载后，并行加载分类和第一页信息，同时注册 resize 监听
onMounted(() =>
{
  loadCategories()
  loadListings()
  window.addEventListener('resize', onResize)
})

// 组件卸载前记得移除监听，避免内存泄漏
onUnmounted(() =>
{
  window.removeEventListener('resize', onResize)
})
</script>

<template>
  <div class="page">
    <!-- 主体：container 是全局工具类（在 responsive.scss 中定义），提供 1200px 最大宽 + 自动居中 + 响应式内边距 -->
    <main class="main container">
      <!-- 搜索栏 -->
      <div class="search-bar">
        <!-- el-input：Element Plus 输入框；v-model 双向绑定；@keyup.enter 回车触发 -->
        <el-input
          v-model="keyword"
          placeholder="搜索标题或描述，例如：宝石、账号、装备"
          clearable
          size="large"
          @keyup.enter="handleSearch"
        >
          <!-- #prefix 是 Element Plus 的具名插槽：把内容渲染到输入框左侧 -->
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-button type="primary" size="large" @click="handleSearch">搜索</el-button>
      </div>

      <!-- 类型筛选（售卖/求购） -->
      <div class="filter-row">
        <span class="filter-label">类型：</span>
        <el-radio-group v-model="activeType" @change="handleSearch">
          <!-- 用 0 作为"全部" sentinel，避免 :value="null" 触发 Element Plus 过期警告 -->
          <el-radio-button :value="0">全部</el-radio-button>
          <el-radio-button :value="1">售卖</el-radio-button>
          <el-radio-button :value="2">求购</el-radio-button>
        </el-radio-group>
      </div>

      <!-- 分类筛选 -->
      <div class="filter-row">
        <span class="filter-label">分类：</span>
        <el-radio-group v-model="activeCategoryId" @change="handleSearch">
          <el-radio-button :value="0">全部</el-radio-button>
          <el-radio-button
            v-for="c in categories"
            :key="c.id"
            :value="c.id"
          >
            {{ c.name }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <!-- 结果区 -->
      <!-- v-loading：Element Plus 的加载指令，为 true 时显示遮罩 -->
      <div class="results" v-loading="loading">
        <!-- 空状态 -->
        <el-empty v-if="!loading && listings.length === 0" description="暂无相关信息" />

        <!-- 卡片网格：使用全局响应式工具类（在 responsive.scss 中定义）
             - grid：display: grid + 默认 gap
             - grid-cols-1     手机（默认，<768px）1 列
             - grid-cols-md-2  平板起（>=768px）2 列
             - grid-cols-lg-4  PC 起（>=1024px）4 列 -->
        <div v-else class="grid grid-cols-1 grid-cols-md-2 grid-cols-lg-4">
          <ListingCard
            v-for="item in listings"
            :key="item.id"
            :listing="item"
            :category-name="getCategoryName(item.categoryId)"
            @click="goDetail"
          />
        </div>

        <!-- 分页 -->
        <div class="pagination" v-if="total > 0">
          <el-pagination
            background
            :layout="paginationLayout"
            :total="total"
            :page-size="pageSize"
            :current-page="currentPage"
            @current-change="handlePageChange"
          />
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped lang="scss">
// @use：SCSS 现代模块导入语法（比旧的 @import 更清晰），把 responsive.scss 里的 mixin 引入本作用域
// as *：把命名空间摊平，直接写 @include mobile { }，不用写 responsive.mobile
@use "@/assets/styles/responsive" as *;

/* scoped：让样式只作用于当前组件，不会污染其他页面
   （全局工具类如 .grid / .container 定义在 responsive.scss 无 scoped，仍可被本模板引用） */
.page
{
    min-height: 100vh;
    background: var(--bg-page);
}

/* —— 主体 —— */
/* .main 自身已通过 .container 拿到 max-width / margin / padding，这里只补顶部间距 */
.main
{
    padding-top: 20px;
    padding-bottom: 20px;
}

.search-bar
{
    display: flex;
    gap: 12px;
    margin-bottom: 20px;

    // 手机：搜索框和按钮上下堆叠（否则一行放不下）
    @include mobile
    {
        flex-direction: column;
    }
}
.search-bar :deep(.el-input)
{
    flex: 1;
}

.filter-row
{
    display: flex;
    align-items: center;
    gap: 12px;
    margin-bottom: 16px;
    flex-wrap: wrap;
}
.filter-label
{
    color: var(--text-regular);
    flex-shrink: 0;
}
/* Element Plus 的 radio-group 是行内元素，超过一行时用换行方式呈现 */
.filter-row :deep(.el-radio-group)
{
    flex-wrap: wrap;
    gap: 4px 0;
}

/* 手机端筛选栏：改成横向滚动而不是挤成多行（选项多时体验更好） */
@include mobile
{
    .filter-row :deep(.el-radio-group)
    {
        flex-wrap: nowrap;
        overflow-x: auto;
        /* 隐藏滚动条视觉噪音（仍可滚动） */
        scrollbar-width: none;

        &::-webkit-scrollbar
        {
            display: none;
        }
    }
}

.pagination
{
    display: flex;
    justify-content: center;
    margin-top: 24px;

    @include mobile
    {
        margin-top: 16px;
    }
}
</style>
