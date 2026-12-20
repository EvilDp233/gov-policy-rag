<template>
  <div class="dash-page" v-loading="loading">
    <!-- 顶部政企典章工作台抬头（红头双线 + 权限视角声明 + 高频入口） -->
    <section class="gov-card exec-header">
      <div class="red-header-rule"></div>
      <div class="exec-body">
        <div class="exec-copy">
          <div class="exec-title-row">
            <h2>合规审稽总览 · {{ auth.user?.displayName }}</h2>
            <span class="scope-pill" :class="overview?.scope === 'GLOBAL' ? 'scope-global' : 'scope-personal'">
              {{ overview?.scope === 'GLOBAL' ? '全局风控与审计视角' : '个人授权隔离视角' }}
            </span>
          </div>
          <p class="exec-sub">
            生效安全策略：<strong>数据库层 RBAC Pre-Filtering 硬过滤</strong> · <strong>5 类 PII 双端自动脱敏</strong> · <strong>TraceId 全链路留痕</strong>
          </p>
        </div>
        <div class="exec-actions">
          <el-button type="primary" @click="router.push('/chat')">发起合规问答</el-button>
          <el-button @click="router.push('/review')">合同合规审查</el-button>
          <el-button @click="router.push('/documents')">浏览授权制度</el-button>
          <el-button v-if="auth.isAdmin" plain @click="router.push('/evaluation')">离线评测看板</el-button>
        </div>
      </div>
    </section>

    <!-- 统一细线分隔指标带（打破传统零散卡片网格） -->
    <section class="gov-card telemetry-band">
      <div class="metric-cell">
        <div class="metric-head">
          <span class="metric-label">当前授权有效制度</span>
          <span class="metric-tag mono">RBAC</span>
        </div>
        <div class="metric-val num">
          {{ kpis.visibleDocCount }}<span class="metric-unit"> / {{ kpis.totalDocCount }} 份</span>
        </div>
        <div class="metric-foot num">可检索条款切片 {{ kpis.visibleChunkCount }} 条</div>
      </div>

      <div class="metric-cell">
        <div class="metric-head">
          <span class="metric-label">{{ overview?.scope === 'GLOBAL' ? '平台累计合规问答' : '我的累计合规问答' }}</span>
          <span class="metric-tag mono">AUDIT</span>
        </div>
        <div class="metric-val num">
          {{ kpis.totalQueries }}<span class="metric-unit"> 次</span>
        </div>
        <div class="metric-foot num">平均耗时 {{ kpis.avgLatencyMs }} ms · 消耗 {{ kpis.totalTokens || 0 }} tok</div>
      </div>

      <div class="metric-cell">
        <div class="metric-head">
          <span class="metric-label">DLP 脱敏与越权拦截</span>
          <span class="metric-tag mono">GUARD</span>
        </div>
        <div class="metric-val num">
          <span class="tone-ochre">{{ kpis.desensitizedCount }}</span><span class="metric-unit"> 脱敏</span>
          <span class="metric-dot">·</span>
          <span class="tone-cinnabar">{{ kpis.refusedCount }}</span><span class="metric-unit"> 拦截</span>
        </div>
        <div class="metric-foot">敏感明文零出域 · 防幻觉门控在线</div>
      </div>

      <div class="metric-cell">
        <div class="metric-head">
          <span class="metric-label">问答质量反馈闭环</span>
          <span class="metric-tag mono">RLHF</span>
        </div>
        <div class="metric-val num feedback-val">
          <span class="fb-pair tone-jade">
            <svg class="ui-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M7 10v12"/><path d="M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2.76a2 2 0 0 0 1.79-1.11L12 2a3.13 3.13 0 0 1 3 3.88Z"/></svg>
            {{ kpis.feedbackUp }}
          </span>
          <span class="metric-unit">/</span>
          <span class="fb-pair tone-cinnabar">
            <svg class="ui-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M17 14V2"/><path d="M9 18.12 10 14H4.17a2 2 0 0 1-1.92-2.56l2.33-8A2 2 0 0 1 6.5 2H20a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.76a2 2 0 0 0-1.79 1.11L12 22a3.13 3.13 0 0 1-3-3.88Z"/></svg>
            {{ kpis.feedbackDown }}
          </span>
        </div>
        <div class="metric-foot">纠错反馈同步沉淀至安全审计台账</div>
      </div>
    </section>

    <!-- RBAC 权限隔离缓存与 FinOps 慢查询治理条（全周细边框 + 淡青玉底色，无单侧粗竖条） -->
    <section class="finops-strip">
      <div class="finops-main">
        <div class="finops-title-row">
          <span class="finops-badge">
            <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>
            FinOps 权限隔离缓存
          </span>
          <span class="finops-ver mono">语料快照 v{{ cacheStats.corpusVersion }}</span>
          <span class="finops-desc">键值绑定 角色×部门×密级×语料版本，制度变更 O(1) 全局失效</span>
        </div>
        <div class="finops-metrics num">
          <span>命中率 <strong>{{ cacheStats.hitRatePct }}%</strong>（{{ cacheStats.hits }} 命中 / {{ cacheStats.misses }} 穿透）</span>
          <span class="finops-sep" aria-hidden="true"></span>
          <span>活跃缓存键 <strong>{{ cacheStats.activeEntries }}</strong> 条</span>
          <span class="finops-sep" aria-hidden="true"></span>
          <span>累计省流 <strong>{{ cacheStats.savedTokens }} tok</strong>（≈ ¥{{ Number(cacheStats.savedCostCny || 0).toFixed(4) }}）</span>
          <span class="finops-sep" aria-hidden="true"></span>
          <span>慢查询告警（≥3.5s）<strong :class="{ 'tone-cinnabar': (kpis.slowQueryCount || 0) > 0 }">{{ kpis.slowQueryCount || 0 }} 次</strong></span>
        </div>
      </div>
      <div v-if="auth.isAdmin" class="finops-actions">
        <el-button size="small" :loading="clearingCache" @click="handleClearCache">
          清空缓存 (v{{ cacheStats.corpusVersion }} → v{{ (cacheStats.corpusVersion || 1) + 1 }})
        </el-button>
      </div>
    </section>

    <!-- 趋势与密级分布图表区 -->
    <section class="chart-grid">
      <div class="gov-card chart-box">
        <div ref="trendChartEl" style="width: 100%; height: 276px"></div>
      </div>
      <div class="gov-card chart-box">
        <div ref="pieChartEl" style="width: 100%; height: 276px"></div>
      </div>
    </section>

    <!-- 底部两列：授权制度目录与最近合规会话（细线列表，拒绝卡片嵌套卡片） -->
    <section class="bottom-grid">
      <div class="gov-card ledger-card">
        <div class="card-head">
          <h3>当前权限可查阅制度（<span class="num">{{ visibleDocs.length }}</span> 份）</h3>
          <el-button link type="primary" @click="router.push('/documents')">查看全部制度</el-button>
        </div>
        <div class="ledger-rows">
          <div v-for="d in visibleDocs" :key="d.id" class="ledger-row" @click="router.push('/documents')">
            <div class="row-main">
              <div class="row-title">《{{ d.title }}》</div>
              <div class="row-sub">
                <span class="mono">{{ d.docCode }}</span> · {{ d.departmentLabel }} · <span class="num">{{ d.chunkCount }}</span> 条切片
              </div>
            </div>
            <span class="mini-stamp mono" :class="`security-badge-${d.securityLevel}`">
              {{ d.securityCode }}
            </span>
          </div>
        </div>
      </div>

      <div class="gov-card ledger-card">
        <div class="card-head">
          <h3>最近合规问答会话</h3>
          <el-button link type="primary" @click="router.push('/chat')">进入对话台</el-button>
        </div>
        <div v-if="recentSessions.length === 0" class="empty-tip">
          暂无历史会话，点击上方“发起合规问答”开始首次检索与多轮追问。
        </div>
        <div v-else class="ledger-rows">
          <div
            v-for="s in recentSessions"
            :key="s.id"
            class="ledger-row"
            @click="router.push({ path: '/chat', query: { sessionId: String(s.id) } })"
          >
            <div class="row-title">{{ s.title }}</div>
            <div class="row-time mono num">{{ formatTime(s.updatedAt) }}</div>
          </div>
        </div>
      </div>
    </section>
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

function handleResize() {
  trendChart?.resize()
  pieChart?.resize()
}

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

function formatTime(v: string) {
  return v ? String(v).replace('T', ' ').slice(0, 16) : ''
}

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

async function renderCharts() {
  await nextTick()
  if (trendChartEl.value && overview.value?.trend) {
    if (!trendChart) trendChart = echarts.init(trendChartEl.value)
    const t = overview.value.trend
    trendChart.setOption({
      title: {
        text: '近 7 日合规问答与拦截趋势',
        textStyle: { fontSize: 14, fontWeight: 600, color: '#141d29' }
      },
      tooltip: {
        trigger: 'axis',
        backgroundColor: '#111a26',
        borderColor: '#111a26',
        textStyle: { color: '#f6f5f0', fontSize: 12 }
      },
      legend: { right: 0, top: 2, textStyle: { color: '#475262', fontSize: 12 } },
      grid: { left: 38, right: 16, bottom: 28, top: 48 },
      xAxis: {
        type: 'category',
        data: t.dates,
        axisLine: { lineStyle: { color: '#e5e1d8' } },
        axisLabel: { color: '#6c7684', fontSize: 11.5 }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        splitLine: { lineStyle: { color: '#efece4' } },
        axisLabel: { color: '#6c7684', fontSize: 11.5 }
      },
      series: [
        {
          name: '总问答量',
          type: 'line',
          smooth: 0.25,
          symbolSize: 6,
          lineStyle: { width: 2.2, color: '#1b365d' },
          areaStyle: { color: 'rgba(27, 54, 93, 0.09)' },
          itemStyle: { color: '#1b365d' },
          data: t.total
        },
        {
          name: '合规拒答 / 拦截',
          type: 'bar',
          barMaxWidth: 18,
          itemStyle: { color: '#b42318', borderRadius: [3, 3, 0, 0] },
          data: t.refused
        }
      ]
    })
  }
  if (pieChartEl.value && overview.value?.securityDistribution) {
    if (!pieChart) pieChart = echarts.init(pieChartEl.value)
    const dist = overview.value.securityDistribution as Array<{ name: string; value: number }>
    const totalDocs = dist.reduce((acc, item) => acc + (Number(item.value) || 0), 0)
    const countMap = new Map(dist.map((d) => [d.name, d.value]))
    pieChart.setOption({
      title: [
        {
          text: '当前授权制度密级结构',
          textStyle: { fontSize: 14, fontWeight: 600, color: '#141d29' }
        },
        {
          text: `${totalDocs}`,
          subtext: '授权制度(份)',
          left: '25%',
          top: '44%',
          textAlign: 'center',
          textStyle: { fontSize: 22, fontWeight: 700, color: '#141d29' },
          subtextStyle: { fontSize: 11, color: '#6c7684' }
        }
      ],
      tooltip: {
        trigger: 'item',
        backgroundColor: '#111a26',
        borderColor: '#111a26',
        textStyle: { color: '#f6f5f0', fontSize: 12 },
        formatter: '{b}：{c} 份 ({d}%)'
      },
      legend: {
        orient: 'vertical',
        right: 6,
        top: 'middle',
        itemGap: 14,
        itemWidth: 10,
        itemHeight: 10,
        textStyle: { color: '#374151', fontSize: 12 },
        formatter: (name: string) => `${name}  ${countMap.get(name) ?? 0} 份`
      },
      series: [
        {
          type: 'pie',
          radius: ['44%', '62%'],
          center: ['26%', '54%'],
          itemStyle: { borderRadius: 4, borderColor: '#ffffff', borderWidth: 2 },
          label: { show: false },
          labelLine: { show: false },
          emphasis: {
            scale: true,
            scaleSize: 4
          },
          color: ['#0e6b54', '#1b365d', '#b42318'],
          data: dist
        }
      ]
    })
  }
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
  loadOverview()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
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

.exec-header {
  overflow: hidden;
}

.exec-body {
  padding: 18px 22px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.exec-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.exec-title-row h2 {
  font-family: var(--font-serif);
  font-size: 20px;
  font-weight: 700;
  margin: 0;
  color: var(--ink-primary);
  letter-spacing: 0.01em;
}

.scope-pill {
  font-size: 11.5px;
  font-weight: 600;
  padding: 2px 9px;
  border-radius: var(--radius-xs);
}

.scope-global {
  background: var(--indigo-tint);
  color: var(--indigo);
  border: 1px solid var(--indigo-border);
}

.scope-personal {
  background: var(--bg-recessed);
  color: var(--ink-secondary);
  border: 1px solid var(--border-strong);
}

.exec-sub {
  margin: 7px 0 0;
  font-size: 13px;
  color: var(--ink-secondary);
}

.exec-sub strong {
  color: var(--ink-primary);
  font-weight: 600;
}

.exec-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

/* Unified Hairline Metric Telemetry Band */
.telemetry-band {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
}

.metric-cell {
  padding: 18px 20px;
  border-right: 1px solid var(--border-hairline);
}

.metric-cell:last-child {
  border-right: none;
}

.metric-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.metric-label {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ink-secondary);
}

.metric-tag {
  font-size: 10.5px;
  color: var(--ink-muted);
  background: var(--bg-recessed);
  padding: 1px 6px;
  border-radius: var(--radius-xs);
}

.metric-val {
  font-size: 26px;
  font-weight: 700;
  margin: 10px 0 6px;
  color: var(--ink-primary);
  line-height: 1.15;
}

.metric-unit {
  font-size: 13px;
  font-weight: 400;
  color: var(--ink-muted);
}

.metric-dot {
  margin: 0 6px;
  color: var(--border-strong);
}

.metric-foot {
  font-size: 12px;
  color: var(--ink-muted);
}

.feedback-val {
  display: flex;
  align-items: center;
  gap: 8px;
}

.fb-pair {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.tone-jade {
  color: var(--jade);
}

.tone-ochre {
  color: var(--ochre);
}

.tone-cinnabar {
  color: var(--cinnabar);
}

/* Full-Perimeter FinOps Cache Strip */
.finops-strip {
  background: var(--jade-tint);
  border: 1px solid var(--jade-border);
  border-radius: var(--radius-md);
  padding: 13px 18px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.finops-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.finops-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 600;
  color: #ffffff;
  background: var(--jade);
  padding: 2px 9px;
  border-radius: var(--radius-xs);
}

.finops-ver {
  font-size: 11.5px;
  color: var(--jade);
  background: #ffffff;
  border: 1px solid var(--jade-border);
  padding: 1px 7px;
  border-radius: var(--radius-xs);
}

.finops-desc {
  font-size: 12.5px;
  color: #2b5c4f;
}

.finops-metrics {
  margin-top: 8px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12.8px;
  color: #1f453b;
}

.finops-metrics strong {
  color: var(--ink-primary);
}

.finops-sep {
  width: 1px;
  height: 12px;
  background: var(--jade-border);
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
  grid-template-columns: 1.25fr 1fr;
  gap: 16px;
}

.ledger-card {
  padding: 16px 20px 10px;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border-hairline);
}

.card-head h3 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ink-primary);
}

.ledger-rows {
  display: flex;
  flex-direction: column;
}

.ledger-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 11px 6px;
  border-bottom: 1px solid var(--border-hairline);
  cursor: pointer;
  transition: background-color 140ms var(--ease-operate);
}

.ledger-row:last-child {
  border-bottom: none;
}

.ledger-row:hover {
  background: var(--bg-subtle);
}

.row-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-primary);
}

.row-sub {
  font-size: 12px;
  color: var(--ink-muted);
  margin-top: 3px;
}

.row-time {
  font-size: 12px;
  color: var(--ink-muted);
  flex-shrink: 0;
}

.mini-stamp {
  font-size: 11px;
  padding: 2px 7px;
  flex-shrink: 0;
}

.empty-tip {
  padding: 32px 12px;
  text-align: center;
  color: var(--ink-muted);
  font-size: 13px;
}

@media (max-width: 1180px) {
  .telemetry-band {
    grid-template-columns: repeat(2, 1fr);
  }
  .metric-cell:nth-child(2) {
    border-right: none;
  }
  .metric-cell:nth-child(1),
  .metric-cell:nth-child(2) {
    border-bottom: 1px solid var(--border-hairline);
  }
  .chart-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}
</style>
