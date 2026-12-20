<template>
  <div class="dash-page" v-loading="loading">
    <!-- 顶部欢迎与安全画像横幅 -->
    <div class="gov-card welcome-banner">
      <div>
        <div class="banner-title">
          欢迎进入 GovPolicyRAG 合规工作台，{{ auth.user?.displayName }}
        </div>
        <div class="banner-sub">
          当前数据视角：<strong>{{ overview?.scope === 'GLOBAL' ? '全局风控与审计视角（管理员）' : '个人授权视角（严格按部门与密级隔离）' }}</strong>
          · 已生效权限策略：<strong>Pre-Filtering 硬过滤 + PII 双端脱敏 + TraceId 留痕</strong>
        </div>
      </div>
      <div class="banner-actions">
        <el-button type="primary" @click="router.push('/chat')">发起合规问答</el-button>
        <el-button plain @click="router.push('/review')">合同合规审查</el-button>
        <el-button plain @click="router.push('/documents')">浏览授权制度</el-button>
        <el-button v-if="auth.isAdmin" plain type="success" @click="router.push('/evaluation')">查看评测看板</el-button>
      </div>
    </div>

    <!-- KPI 指标卡 -->
    <div class="kpi-grid">
      <div class="gov-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">当前授权有效制度</span>
          <el-tag size="small" type="primary" effect="plain">RBAC</el-tag>
        </div>
        <div class="kpi-val">{{ kpis.visibleDocCount }} <span class="kpi-unit">/ {{ kpis.totalDocCount }} 份</span></div>
        <div class="kpi-foot">授权可检索条款切片：{{ kpis.visibleChunkCount }} 条</div>
      </div>

      <div class="gov-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">{{ overview?.scope === 'GLOBAL' ? '平台累计合规问答' : '我的累计合规问答' }}</span>
          <el-tag size="small" type="info" effect="plain">审计留痕</el-tag>
        </div>
        <div class="kpi-val">{{ kpis.totalQueries }} <span class="kpi-unit">次</span></div>
        <div class="kpi-foot">平均耗时：{{ kpis.avgLatencyMs }} ms · 累计消耗：{{ kpis.totalTokens || 0 }} tok</div>
      </div>

      <div class="gov-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">PII 脱敏 / 越权拒答防护</span>
          <el-tag size="small" type="warning" effect="plain">DLP</el-tag>
        </div>
        <div class="kpi-val warn">{{ kpis.desensitizedCount }} <span class="kpi-unit">次脱敏</span> · <span class="danger-num">{{ kpis.refusedCount }}</span> <span class="kpi-unit">次拦截</span></div>
        <div class="kpi-foot">敏感明文零出域 · 防幻觉门控在线</div>
      </div>

      <div class="gov-card kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">回答质量反馈闭环</span>
          <el-tag size="small" type="success" effect="plain">RLHF</el-tag>
        </div>
        <div class="kpi-val ok">👍 {{ kpis.feedbackUp }} <span class="kpi-unit">/ 👎 {{ kpis.feedbackDown }}</span></div>
        <div class="kpi-foot">支持逐条点踩纠错沉淀至审计台账</div>
      </div>
    </div>

    <!-- RBAC 权限隔离缓存与 FinOps 慢查询可观测性条 -->
    <div class="gov-card finops-bar">
      <div class="finops-left">
        <div class="finops-title">
          <el-tag size="small" type="success" effect="dark">FinOps · 零越权缓存</el-tag>
          <span>RBAC 权限域隔离缓存 &amp; 慢查询可观测性</span>
          <el-tag size="small" type="info" effect="plain">语料版本 v{{ cacheStats.corpusVersion }}</el-tag>
        </div>
        <div class="finops-metrics">
          <span>命中率：<strong>{{ cacheStats.hitRatePct }}%</strong>（{{ cacheStats.hits }} 命中 / {{ cacheStats.misses }} 穿透）</span>
          <span>活跃缓存键：<strong>{{ cacheStats.activeEntries }}</strong> 条</span>
          <span>累计省流：<strong>{{ cacheStats.savedTokens }} tok</strong>（≈ ¥{{ Number(cacheStats.savedCostCny || 0).toFixed(4) }}）</span>
          <span>慢查询告警（≥3.5s）：<strong :class="{ 'danger-num': (kpis.slowQueryCount || 0) > 0 }">{{ kpis.slowQueryCount || 0 }} 次</strong></span>
        </div>
      </div>
      <div class="finops-actions" v-if="auth.isAdmin">
        <el-button size="small" type="warning" plain :loading="clearingCache" @click="handleClearCache">
          清空权限隔离缓存 (v{{ cacheStats.corpusVersion }} → v{{ (cacheStats.corpusVersion || 1) + 1 }})
        </el-button>
      </div>
    </div>

    <!-- 图表区 -->
    <div class="chart-grid">
      <div class="gov-card chart-box">
        <div ref="trendChartEl" style="width: 100%; height: 270px"></div>
      </div>
      <div class="gov-card chart-box">
        <div ref="pieChartEl" style="width: 100%; height: 270px"></div>
      </div>
    </div>

    <!-- 底部两列：授权制度速览 + 最近历史会话 -->
    <div class="bottom-grid">
      <div class="gov-card list-card">
        <div class="card-head">
          <h4>当前权限可查阅制度（{{ visibleDocs.length }} 份）</h4>
          <el-button link type="primary" @click="router.push('/documents')">查看全部</el-button>
        </div>
        <div class="doc-mini-list">
          <div v-for="d in visibleDocs" :key="d.id" class="doc-mini-item" @click="router.push('/documents')">
            <div>
              <div class="doc-mini-title">《{{ d.title }}》</div>
              <div class="doc-mini-sub">{{ d.docCode }} · {{ d.departmentLabel }} · {{ d.chunkCount }} 条切片</div>
            </div>
            <el-tag :class="`security-badge-${d.securityLevel}`" size="small" effect="plain">
              {{ d.securityCode }}
            </el-tag>
          </div>
        </div>
      </div>

      <div class="gov-card list-card">
        <div class="card-head">
          <h4>最近合规问答会话</h4>
          <el-button link type="primary" @click="router.push('/chat')">进入对话</el-button>
        </div>
        <div v-if="recentSessions.length === 0" class="empty-tip">
          暂无历史会话，点击上方“发起合规问答”开始首次检索与多轮对话。
        </div>
        <div v-else class="session-mini-list">
          <div
            v-for="s in recentSessions"
            :key="s.id"
            class="session-mini-item"
            @click="router.push({ path: '/chat', query: { sessionId: String(s.id) } })"
          >
            <div class="session-title">{{ s.title }}</div>
            <div class="session-time">{{ formatTime(s.updatedAt) }}</div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { cacheApi, dashboardApi } from '@/api/client'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const clearingCache = ref(false)
const overview = ref<any>(null)
const trendChartEl = ref<HTMLElement | null>(null)
const pieChartEl = ref<HTMLElement | null>(null)
let trendChart: echarts.ECharts | null = null
let pieChart: echarts.ECharts | null = null

const kpis = computed(() => overview.value?.kpis || {
  visibleDocCount: 0,
  totalDocCount: 0,
  visibleChunkCount: 0,
  totalQueries: 0,
  desensitizedCount: 0,
  refusedCount: 0,
  avgLatencyMs: 0,
  feedbackUp: 0,
  feedbackDown: 0,
  totalTokens: 0,
  cacheHitCount: 0,
  slowQueryCount: 0
})
const cacheStats = computed(() => overview.value?.cacheStats || {
  corpusVersion: 1,
  activeEntries: 0,
  hits: 0,
  misses: 0,
  hitRatePct: 0,
  savedTokens: 0,
  savedCostCny: 0
})
const visibleDocs = computed(() => overview.value?.visibleDocuments || [])
const recentSessions = computed(() => overview.value?.recentSessions || [])

async function loadOverview() {
  loading.value = true
  try {
    overview.value = await dashboardApi.overview()
    await renderCharts()
  } finally {
    loading.value = false
  }
}

async function handleClearCache() {
  clearingCache.value = true
  try {
    const res = await cacheApi.clear()
    ElMessage.success(res.message || '权限隔离缓存已清空')
    await loadOverview()
  } finally {
    clearingCache.value = false
  }
}

function formatTime(v: string) {
  return v ? String(v).replace('T', ' ').slice(0, 16) : ''
}

async function renderCharts() {
  await nextTick()
  if (trendChartEl.value && overview.value?.trend) {
    if (!trendChart) trendChart = echarts.init(trendChartEl.value)
    const t = overview.value.trend
    trendChart.setOption({
      title: { text: '近 7 日合规问答与风控拦截趋势', textStyle: { fontSize: 14, color: '#0f172a' } },
      tooltip: { trigger: 'axis' },
      legend: { right: 0, top: 0 },
      grid: { left: 40, right: 16, bottom: 28, top: 48 },
      xAxis: { type: 'category', data: t.dates },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        { name: '总问答量', type: 'line', smooth: true, areaStyle: { opacity: 0.14 }, itemStyle: { color: '#2563eb' }, data: t.total },
        { name: '合规拒答/拦截', type: 'bar', barMaxWidth: 20, itemStyle: { color: '#ef4444' }, data: t.refused }
      ]
    })
  }
  if (pieChartEl.value && overview.value?.securityDistribution) {
    if (!pieChart) pieChart = echarts.init(pieChartEl.value)
    pieChart.setOption({
      title: { text: '当前可见制度密级分布', textStyle: { fontSize: 14, color: '#0f172a' } },
      tooltip: { trigger: 'item' },
      legend: { bottom: 0 },
      series: [
        {
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['50%', '48%'],
          itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
          color: ['#10b981', '#3b82f6', '#ef4444'],
          data: overview.value.securityDistribution
        }
      ]
    })
  }
}

onMounted(async () => {
  await loadOverview()
})

onBeforeUnmount(() => {
  trendChart?.dispose()
  pieChart?.dispose()
})
</script>

<style scoped>
.dash-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.welcome-banner {
  padding: 20px 24px;
  background: linear-gradient(120deg, #0f254b 0%, #1d4ed8 100%);
  color: #fff;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}
.banner-title {
  font-size: 19px;
  font-weight: 700;
}
.banner-sub {
  margin-top: 6px;
  font-size: 13px;
  color: #dbeafe;
}
.banner-actions {
  display: flex;
  gap: 10px;
}
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.kpi-card {
  padding: 16px 18px;
}
.kpi-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.kpi-label {
  font-size: 13px;
  color: #64748b;
  font-weight: 500;
}
.kpi-val {
  font-size: 26px;
  font-weight: 700;
  margin: 10px 0 6px;
  color: #0f172a;
}
.kpi-val.warn {
  color: #d97706;
}
.kpi-val.ok {
  color: #059669;
}
.danger-num {
  color: #dc2626;
}
.kpi-unit {
  font-size: 13px;
  font-weight: 400;
  color: #64748b;
}
.kpi-foot {
  font-size: 12px;
  color: #94a3b8;
}
.finops-bar {
  padding: 14px 18px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  border-left: 4px solid #10b981;
}
.finops-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}
.finops-metrics {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  font-size: 12.8px;
  color: #475569;
}
.finops-metrics strong {
  color: #0f172a;
}
.chart-grid {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 16px;
}
.chart-box {
  padding: 16px 18px;
}
.bottom-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 16px;
}
.list-card {
  padding: 16px 18px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.card-head h4 {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}
.doc-mini-list, .session-mini-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.doc-mini-item, .session-mini-item {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  cursor: pointer;
  transition: all 0.15s;
}
.doc-mini-item:hover, .session-mini-item:hover {
  border-color: #2563eb;
  background: #f8fbff;
}
.doc-mini-title {
  font-size: 13.5px;
  font-weight: 600;
  color: #1e293b;
}
.doc-mini-sub {
  font-size: 12px;
  color: #64748b;
  margin-top: 3px;
}
.session-title {
  font-size: 13.5px;
  color: #1e293b;
  font-weight: 500;
}
.session-time {
  font-size: 12px;
  color: #94a3b8;
}
.empty-tip {
  padding: 26px 12px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}
</style>
