<script setup lang="ts">
// 管理后台仪表板
// 展示 4 类信息：
//   - 顶部 3 个统计卡片（总信息、总用户、近 7 天新增）
//   - 分类分布（横向条形图）
//   - 近 7 天每日发布（纵向条形图）
//
// 为什么不用 ECharts / Chart.js？
//   - v1 阶段图表简单（就是柱状+条状），CSS + el-progress 完全够用
//   - 引入 ECharts (~1MB gzipped) 得不偿失
//   - 未来指标复杂化（趋势对比、下钻）时再切 ECharts 也不迟

import { ref, computed, onMounted } from 'vue'
import {
  UnorderedListOutlined,
  UserOutlined,
  LineChartOutlined
} from '@ant-design/icons-vue'
import { fetchStatistics, type Statistics } from '@/api/admin'

const stats = ref<Statistics | null>(null)
const loading = ref(false)

/**
 * 拉取仪表板数据
 * 一次接口调用返回全部指标，无需多次请求
 */
async function loadStats()
{
  loading.value = true
  try
  {
    const res = await fetchStatistics()
    stats.value = res.data
  }
  catch
  {
    // 拦截器已经弹过 401/403/500 的提示
  }
  finally
  {
    loading.value = false
  }
}

/**
 * 分类条形图的最大值：所有分类的 count 里最大的一个
 * 用来把条长归一化 —— 最大的那条占 100%，其余按比例
 * 空数组时返回 1，避免除零
 */
const maxCategoryCount = computed(() =>
{
  const list = stats.value?.categoryStats ?? []
  if (list.length === 0) return 1
  return Math.max(...list.map(c => c.count), 1)
})

/**
 * 近 7 天每日发布图的最大值，用途同上
 */
const maxDailyCount = computed(() =>
{
  const list = stats.value?.dailyStats ?? []
  if (list.length === 0) return 1
  return Math.max(...list.map(d => d.count), 1)
})

/**
 * 折算成百分比（0-100）
 * a-progress 的 percent 需要 0-100 的数字
 */
function toPercent(count: number, max: number): number
{
  return Math.round((count / max) * 100)
}

/**
 * 把 yyyy-MM-dd 简化成 MM-DD，节省 X 轴空间
 */
function shortDate(date: string): string
{
  return date.length >= 10 ? date.substring(5) : date
}

onMounted(loadStats)
</script>

<template>
  <!-- a-spin：AntD 没有 v-loading 指令，用旋转指示器包裹整页 -->
  <a-spin :spinning="loading">
    <div class="dashboard">
      <h2 class="page-title">仪表板</h2>

      <!-- —— 顶部统计卡片 —— -->
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-icon" style="background: #e6f4ff; color: #1677ff">
            <UnorderedListOutlined />
          </div>
          <div class="stat-content">
            <div class="stat-label">总信息数</div>
            <div class="stat-value">{{ stats?.totalListings ?? '-' }}</div>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-icon" style="background: #f6ffed; color: #52c41a">
            <UserOutlined />
          </div>
          <div class="stat-content">
            <div class="stat-label">注册用户</div>
            <div class="stat-value">{{ stats?.totalUsers ?? '-' }}</div>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-icon" style="background: #fffbe6; color: #faad14">
            <LineChartOutlined />
          </div>
          <div class="stat-content">
            <div class="stat-label">近 7 天新增</div>
            <div class="stat-value">{{ stats?.recentListingCount ?? '-' }}</div>
          </div>
        </div>
      </div>

      <!-- —— 分类分布：横向条形图 —— -->
      <div class="panel">
        <h3 class="panel-title">分类分布</h3>
        <a-empty v-if="!stats?.categoryStats?.length" description="暂无数据" />
        <div v-else class="category-list">
          <div
            v-for="c in stats.categoryStats"
            :key="c.categoryId"
            class="category-row"
          >
            <span class="category-name">{{ c.categoryName }}</span>
            <!-- a-progress：AntD 进度条，:percent 是 0-100 -->
            <!-- :show-info="false" 隐藏右侧默认的百分比数字，用自己的 count 展示 -->
            <a-progress
              :percent="toPercent(c.count, maxCategoryCount)"
              :show-info="false"
              :stroke-width="14"
              class="category-bar"
            />
            <span class="category-count">{{ c.count }}</span>
          </div>
        </div>
      </div>

      <!-- —— 近 7 天每日发布：纵向柱状图 —— -->
      <div class="panel">
        <h3 class="panel-title">近 7 天每日发布</h3>
        <a-empty v-if="!stats?.dailyStats?.length" description="暂无数据" />
        <div v-else class="daily-chart">
          <div
            v-for="d in stats.dailyStats"
            :key="d.date"
            class="daily-col"
          >
            <!-- 柱子高度：按百分比设置 min-height 保证极小值也可见 -->
            <div class="daily-bar-wrap">
              <div
                class="daily-bar"
                :style="{ height: toPercent(d.count, maxDailyCount) + '%' }"
                :title="`${d.date}：${d.count} 条`"
              >
                <span v-if="d.count > 0" class="daily-count">{{ d.count }}</span>
              </div>
            </div>
            <span class="daily-date">{{ shortDate(d.date) }}</span>
          </div>
        </div>
      </div>
    </div>
  </a-spin>
</template>

<style scoped>
.dashboard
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

/* —— 统计卡片区 —— */
.stat-grid
{
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

.stat-card
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  padding: 20px;
  display: flex;
  align-items: center;
  gap: 16px;
  box-shadow: var(--shadow-xs);
  transition: box-shadow 0.2s, transform 0.2s;
}
.stat-card:hover
{
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.stat-icon
{
  width: 56px;
  height: 56px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}

.stat-content
{
  flex: 1;
  min-width: 0;
}

.stat-label
{
  color: var(--text-secondary);
  font-size: 13px;
  margin-bottom: 4px;
}

.stat-value
{
  font-size: 28px;
  color: var(--text-primary);
  font-weight: 600;
  line-height: 1;
}

/* —— 面板通用样式 —— */
.panel
{
  background: #fff;
  border: 1px solid var(--border-lighter);
  border-radius: var(--radius-lg);
  padding: 22px;
  margin-bottom: 20px;
  box-shadow: var(--shadow-xs);
}

.panel-title
{
  margin: 0 0 18px;
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}

/* —— 分类分布条形图 —— */
.category-list
{
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.category-row
{
  display: grid;
  /* 三栏：名字（100px 定宽） / 条形（弹性） / 数字（右对齐 60px） */
  grid-template-columns: 100px 1fr 60px;
  align-items: center;
  gap: 12px;
}

.category-name
{
  color: var(--text-regular);
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-bar :deep(.ant-progress-outer)
{
  /* 条形图不需要圆润的两端 */
  border-radius: 4px;
}

.category-bar :deep(.ant-progress-bg)
{
  border-radius: 4px !important;
}

.category-count
{
  text-align: right;
  color: var(--text-primary);
  font-weight: 600;
}

/* —— 近 7 天柱状图 —— */
.daily-chart
{
  display: flex;
  align-items: flex-end;
  gap: 8px;
  height: 200px;
}

.daily-col
{
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  height: 100%;
}

.daily-bar-wrap
{
  /* 柱子的容器：从底部生长的关键在 align-items: flex-end */
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.daily-bar
{
  width: 60%;
  min-height: 4px;
  background: var(--gradient-brand);
  border-radius: 6px 6px 0 0;
  position: relative;
  display: flex;
  justify-content: center;
  align-items: flex-start;
  transition: opacity 0.2s;
}
.daily-bar:hover
{
  opacity: 0.85;
}

.daily-count
{
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  padding: 4px 0;
}

.daily-date
{
  color: var(--text-secondary);
  font-size: 12px;
}

/* —— 响应式 —— */
@media (max-width: 1023px)
{
  .stat-grid
  {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 767px)
{
  .stat-grid
  {
    grid-template-columns: 1fr;
    gap: 12px;
  }
  .stat-card
  {
    padding: 16px;
  }
  .stat-value
  {
    font-size: 22px;
  }
  .category-row
  {
    /* 手机上名字栏收窄 */
    grid-template-columns: 70px 1fr 50px;
    gap: 8px;
  }
  .daily-chart
  {
    height: 160px;
    gap: 4px;
  }
  .daily-count
  {
    font-size: 10px;
  }
}
</style>
