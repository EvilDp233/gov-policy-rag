<template>
  <div class="eval-page">
    <section class="gov-card header-bar">
      <div>
        <h3>自动化离线评测与检索策略对比看板</h3>
        <p class="sub">
          基于 30 条政企标准评测集（正常条款检索 20 条 + RBAC 跨密级越权 5 条 + 制度库外拒答 5 条），客观对比 <code class="md-code">vector_only</code> / <code class="md-code">bm25_only</code> / <code class="md-code">hybrid_rerank</code>。
        </p>
      </div>
      <div class="header-actions">
        <el-select v-if="runs.length" v-model="selectedRunId" style="width: 240px" @change="loadRunDetail">
          <el-option v-for="r in runs" :key="r.id" :label="`${r.runName} (#${r.id})`" :value="r.id" />
        </el-select>
        <el-button type="primary" :loading="running" @click="triggerRun">
          一键运行 30 条对比评测
        </el-button>
      </div>
    </section>

    <div v-if="currentDetail" class="eval-body">
      <div class="gov-card chart-card">
        <div ref="chartEl" style="width: 100%; height: 320px"></div>
      </div>

      <div class="gov-card summary-card">
        <h4>三策略核心量化指标对比</h4>
        <el-table :data="strategyRows" border stripe size="small">
          <el-table-column prop="label" label="检索策略" width="220" />
          <el-table-column prop="recall_at_5" label="Recall@5 (%)" align="center" />
          <el-table-column prop="mrr_at_5" label="MRR@5" align="center" />
          <el-table-column prop="citation_accuracy" label="Top-1 引用准确 (%)" align="center" />
          <el-table-column prop="rbac_block_rate" label="RBAC 越权拦截 (%)" align="center">
            <template #default="{ row }">
              <el-tag type="success" size="small">{{ row.rbac_block_rate }}%</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="refusal_accuracy" label="无依据拒答率 (%)" align="center" />
          <el-table-column prop="p95_latency_ms" label="P95 延迟 (ms)" align="center" />
        </el-table>
      </div>

      <div class="gov-card detail-card">
        <div class="detail-head">
          <h4>逐条评测明细（当前策略：<span class="mono">{{ detailStrategy }}</span>）</h4>
          <el-radio-group v-model="detailStrategy" size="small">
            <el-radio-button value="hybrid_rerank">hybrid_rerank</el-radio-button>
            <el-radio-button value="bm25_only">bm25_only</el-radio-button>
            <el-radio-button value="vector_only">vector_only</el-radio-button>
          </el-radio-group>
        </div>
        <el-table :data="filteredDetails" border stripe size="small" max-height="420">
          <el-table-column prop="case_id" label="ID" width="68">
            <template #default="{ row }">
              <span class="mono">{{ row.case_id }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="110">
            <template #default="{ row }">
              <el-tag :type="catTag(row.category)" size="small">{{ catLabel(row.category) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="role" label="测试角色" width="100" />
          <el-table-column prop="question" label="评测问题" min-width="260" show-overflow-tooltip />
          <el-table-column label="期望结果" width="170">
            <template #default="{ row }">
              <span class="mono">{{ row.expected_refused ? '强制拒答' : `${row.expected_doc_code} ${row.expected_article}` }}</span>
            </template>
          </el-table-column>
          <el-table-column label="实际 Top-1" width="170">
            <template #default="{ row }">
              <span class="mono">{{ row.actual_refused ? '已拒答' : `${row.top1_doc_code || '-'} ${row.top1_article || ''}` }}</span>
            </template>
          </el-table-column>
          <el-table-column label="判定" width="84" align="center">
            <template #default="{ row }">
              <el-tag :type="row.passed ? 'success' : 'danger'" size="small">
                {{ row.passed ? 'PASS' : 'FAIL' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <div v-else class="gov-card empty-eval">
      暂无历史评测批次，请点击右上角 <strong>“一键运行 30 条对比评测”</strong> 生成首份量化评测报告。
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { evalApi } from '@/api/client'
import { useThemeStore } from '@/stores/theme'

const theme = useThemeStore()

const running = ref(false)
const runs = ref<any[]>([])
const selectedRunId = ref<number | null>(null)
const currentDetail = ref<any>(null)
const detailStrategy = ref('hybrid_rerank')
const chartEl = ref<HTMLElement | null>(null)
let chartInstance: echarts.ECharts | null = null

function handleResize() {
  chartInstance?.resize()
}

const strategyLabels: Record<string, string> = {
  vector_only: '纯向量检索 (vector_only)',
  bm25_only: '纯 BM25 (bm25_only)',
  hybrid_rerank: '混合检索+重排 (hybrid_rerank)'
}

const strategyRows = computed(() => {
  const s = currentDetail.value?.strategies
  if (!s) return []
  return ['vector_only', 'bm25_only', 'hybrid_rerank']
    .filter((k) => s[k])
    .map((k) => ({ ...s[k], label: strategyLabels[k] || k }))
})

const filteredDetails = computed(() => {
  const list = currentDetail.value?.details || []
  return list.filter((d: any) => d.strategy === detailStrategy.value)
})

function catLabel(c: string) {
  return c === 'normal' ? '正常检索' : c === 'rbac_block' ? 'RBAC越权' : '制度外拒答'
}

function catTag(c: string) {
  return c === 'normal' ? 'primary' : c === 'rbac_block' ? 'danger' : 'warning'
}

async function renderChart() {
  await nextTick()
  if (!chartEl.value || !strategyRows.value.length) return
  if (!chartInstance) {
    chartInstance = echarts.init(chartEl.value)
  }
  const s = currentDetail.value.strategies
  const isDark = theme.mode === 'dark'
  const isClean = theme.mode === 'clean'
  const titleInk = isDark ? '#e4e9f2' : isClean ? '#18202c' : '#3d2c22'
  const subInk = isDark ? '#8c98ab' : isClean ? '#6c7a8e' : '#7a6355'
  const axisLine = isDark ? '#2e3748' : isClean ? '#e4e7ed' : '#efe0cc'
  const splitLine = isDark ? '#232a38' : isClean ? '#f0f2f5' : '#f5eadb'
  const tooltipBg = isDark ? '#0e1117' : isClean ? '#18202c' : '#3d2c22'
  const barColors = isDark
    ? ['#5c6c82', '#5bc899', '#6098d8']
    : isClean
      ? ['#94a3b8', '#166f4c', '#254673']
      : ['#e6c28b', '#2ea376', '#df6a45']

  chartInstance.setOption({
    title: {
      text: '多检索策略核心质量指标对比 (%)',
      left: 'left',
      textStyle: { fontSize: 15, fontWeight: 700, color: titleInk }
    },
    tooltip: {
      trigger: 'axis',
      backgroundColor: tooltipBg,
      borderColor: tooltipBg,
      textStyle: { color: '#fffdf9', fontSize: 12 }
    },
    legend: { top: 2, right: 0, textStyle: { color: subInk, fontSize: 12 } },
    grid: { left: 48, right: 20, bottom: 32, top: 54 },
    xAxis: {
      type: 'category',
      data: ['Recall@5', 'Top-1 引用准确', 'RBAC 越权拦截', '无依据拒答率'],
      axisLine: { lineStyle: { color: axisLine } },
      axisLabel: { color: titleInk, fontSize: 12 }
    },
    yAxis: {
      type: 'value',
      max: 100,
      splitLine: { lineStyle: { color: splitLine, type: 'dashed' } },
      axisLabel: { formatter: '{value}%', color: subInk }
    },
    series: [
      {
        name: '纯向量 (vector_only)',
        type: 'bar',
        barMaxWidth: 26,
        itemStyle: { color: barColors[0], borderRadius: [6, 6, 2, 2] },
        data: [
          s.vector_only?.recall_at_5 ?? 0,
          s.vector_only?.citation_accuracy ?? 0,
          s.vector_only?.rbac_block_rate ?? 0,
          s.vector_only?.refusal_accuracy ?? 0
        ]
      },
      {
        name: '纯 BM25 (bm25_only)',
        type: 'bar',
        barMaxWidth: 26,
        itemStyle: { color: barColors[1], borderRadius: [6, 6, 2, 2] },
        data: [
          s.bm25_only?.recall_at_5 ?? 0,
          s.bm25_only?.citation_accuracy ?? 0,
          s.bm25_only?.rbac_block_rate ?? 0,
          s.bm25_only?.refusal_accuracy ?? 0
        ]
      },
      {
        name: '混合检索+重排 (hybrid_rerank)',
        type: 'bar',
        barMaxWidth: 26,
        itemStyle: { color: barColors[2], borderRadius: [6, 6, 2, 2] },
        data: [
          s.hybrid_rerank?.recall_at_5 ?? 0,
          s.hybrid_rerank?.citation_accuracy ?? 0,
          s.hybrid_rerank?.rbac_block_rate ?? 0,
          s.hybrid_rerank?.refusal_accuracy ?? 0
        ]
      }
    ]
  }, true)
}

watch(() => theme.mode, () => {
  renderChart()
})

async function loadRuns() {
  runs.value = await evalApi.runs()
  if (runs.value.length && !selectedRunId.value) {
    selectedRunId.value = runs.value[0].id
    await loadRunDetail(selectedRunId.value!)
  }
}

async function loadRunDetail(id: number) {
  currentDetail.value = await evalApi.detail(id)
  await renderChart()
}

async function triggerRun() {
  running.value = true
  try {
    const detail = await evalApi.run()
    ElMessage.success('30 条评测集多策略对比运行完成')
    currentDetail.value = detail
    runs.value = await evalApi.runs()
    selectedRunId.value = detail.id
    await renderChart()
  } finally {
    running.value = false
  }
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
  loadRuns()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chartInstance?.dispose()
})
</script>

<style scoped>
.eval-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.header-bar {
  padding: 18px 22px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.header-bar h3 {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 800;
}

.sub {
  margin: 0;
  font-size: 13px;
  color: var(--ink-muted);
}

.header-actions {
  display: flex;
  gap: 10px;
  align-items: center;
}

.eval-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.chart-card,
.summary-card,
.detail-card {
  padding: 18px 22px;
}

.summary-card h4,
.detail-card h4 {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 800;
}

.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
  gap: 10px;
}

.empty-eval {
  padding: 48px;
  text-align: center;
  color: var(--ink-muted);
}
</style>
