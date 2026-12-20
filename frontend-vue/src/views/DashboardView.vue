<template>
  <div class="dash-page" v-loading="loading">
    <!-- 顶部工作台标题栏 + 右侧状态条 -->
    <section class="story-header">
      <div class="header-left">
        <BrandSeal :size="44" />
        <div>
          <div class="header-title-row">
            <h2>合规审稽工作台 · {{ auth.user?.displayName }}</h2>
            <svg v-if="theme.mode === 'storybook'" class="sparkle-star" viewBox="0 0 24 24" fill="#F2B93B" aria-hidden="true">
              <path d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z" />
            </svg>
          </div>
          <p class="header-sub">
            {{ overview?.scope === 'GLOBAL' ? '全局风控与审计视角' : '个人密级隔离视角' }} · Pre-Filtering 硬过滤、PII 双端脱敏与 TraceId 留痕已全部开启
          </p>
        </div>
      </div>

      <div class="header-status-box">
        <div class="status-pill">
          <svg class="star-mini" viewBox="0 0 24 24" :fill="theme.mode === 'storybook' ? '#E89A2D' : 'var(--mint)'" aria-hidden="true">
            <path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z" />
          </svg>
          <span class="num">4 / 4 防护就绪</span>
        </div>
        <div class="segment-bars" :class="`seg-theme-${theme.mode}`" aria-hidden="true">
          <span class="seg seg-1"></span>
          <span class="seg seg-2"></span>
          <span class="seg seg-3"></span>
          <span class="seg seg-4"></span>
          <span class="seg seg-5"></span>
        </div>
      </div>
    </section>

    <!-- ① 核心合规状态与快捷入口卡片组 -->
    <section class="section-wrap">
      <div class="section-heading">
        <div class="sec-left">
          <span class="step-num">1</span>
          <span>核心合规状态与快捷入口</span>
        </div>
        <span class="sec-hint">点击任意卡片直达对应工作区</span>
      </div>

      <div class="story-card-grid">
        <article class="gov-card flow-card" @click="router.push('/documents')">
          <div class="fc-top">
            <span class="check-circle">✓</span>
            <span class="fc-state"><span class="state-dot"></span>授权在线</span>
          </div>
          <h3 class="fc-title">制度知识库</h3>
          <span class="fc-tag tag-butter">查哪些制度</span>
          <div class="fc-well">
            <div class="well-big num">{{ kpis.visibleDocCount }} / {{ kpis.totalDocCount }} 份</div>
            <div class="well-desc num">已就绪条款切片 {{ kpis.visibleChunkCount }} 条，严格按密级过滤</div>
          </div>
          <div class="fc-foot">
            <span class="fc-meta">RBAC 硬隔离</span>
            <span class="fc-link link-coral">浏览制度 →</span>
          </div>
        </article>

        <article class="gov-card flow-card" @click="router.push('/chat')">
          <div class="fc-top">
            <span class="check-circle">✓</span>
            <span class="fc-state"><span class="state-dot"></span>流式就绪</span>
          </div>
          <h3 class="fc-title">合规智能问答</h3>
          <span class="fc-tag tag-peach">问条款溯源</span>
          <div class="fc-well">
            <div class="well-big num">{{ kpis.totalQueries }} 次问答</div>
            <div class="well-desc num">平均耗时 {{ kpis.avgLatencyMs }} ms · 累计 {{ kpis.totalTokens || 0 }} tok</div>
          </div>
          <div class="fc-foot">
            <span class="fc-meta">SSE 思考流</span>
            <span class="fc-link link-coral">发起提问 →</span>
          </div>
        </article>

        <article class="gov-card flow-card" @click="router.push('/review')">
          <div class="fc-top">
            <span class="check-circle">✓</span>
            <span class="fc-state"><span class="state-dot"></span>双引擎护航</span>
          </div>
          <h3 class="fc-title">脱敏与风控拦截</h3>
          <span class="fc-tag tag-mint">防泄露防幻觉</span>
          <div class="fc-well">
            <div class="well-big num">{{ kpis.desensitizedCount }} 脱敏 · {{ kpis.refusedCount }} 拦截</div>
            <div class="well-desc">5 类个人敏感明文零出域，支持合同红线双引擎排雷</div>
          </div>
          <div class="fc-foot">
            <span class="fc-meta">DLP + 合同审查</span>
            <span class="fc-link link-mint">审查合同 →</span>
          </div>
        </article>

        <article class="gov-card flow-card" @click="router.push(auth.isAdmin ? '/audit' : '/chat')">
          <div class="fc-top">
            <span class="check-circle">✓</span>
            <span class="fc-state"><span class="state-dot"></span>闭环沉淀</span>
          </div>
          <h3 class="fc-title">质量复核闭环</h3>
          <span class="fc-tag tag-lavender">持续优化</span>
          <div class="fc-well">
            <div class="well-big num">{{ kpis.feedbackUp }} 准确 / {{ kpis.feedbackDown }} 纠错</div>
            <div class="well-desc">每条问答支持一键点踩备注，自动沉淀至安全审计台账</div>
          </div>
          <div class="fc-foot">
            <span class="fc-meta">RLHF 反馈</span>
            <span class="fc-link link-lavender">{{ auth.isAdmin ? '查审计账 →' : '去体验 →' }}</span>
          </div>
        </article>
      </div>
    </section>

    <!-- ② FinOps 权限隔离缓存与慢查询操作条 -->
    <section class="gov-card finops-panel">
      <div class="fp-top">
        <div class="fp-title">
          <svg class="diamond-star" viewBox="0 0 24 24" fill="var(--coral)" aria-hidden="true">
            <path d="M12 2L14.5 9.5L22 12L14.5 14.5L12 22L9.5 14.5L2 12L9.5 9.5L12 2Z" />
          </svg>
          <span>FinOps 权限隔离缓存与慢查询可观测性</span>
        </div>
        <span class="fp-ver mono">语料快照 v{{ cacheStats.corpusVersion }} · TTL 15min</span>
      </div>

      <div class="fp-mid">
        <div class="fp-actions-left">
          <el-button type="primary" size="small" @click="router.push('/chat')">发起合规问答</el-button>
          <el-button size="small" class="btn-butter" @click="router.push('/review')">合同合规排雷</el-button>
          <el-button v-if="auth.isAdmin" size="small" @click="router.push('/evaluation')">运行 30 条评测</el-button>
        </div>

        <div class="fp-actions-right">
          <span class="stat-badge badge-mint num">命中率 {{ cacheStats.hitRatePct }}%</span>
          <span class="stat-badge badge-butter num">省流 {{ cacheStats.savedTokens }} tok</span>
          <span class="stat-badge num" :class="(kpis.slowQueryCount || 0) > 0 ? 'badge-rose' : 'badge-sky'">
            慢查询 {{ kpis.slowQueryCount || 0 }} 次
          </span>
          <el-button
            v-if="auth.isAdmin"
            size="small"
            plain
            type="danger"
            :loading="clearingCache"
            @click="handleClearCache"
          >
            清空缓存
          </el-button>
        </div>
      </div>

      <p class="fp-note">
        缓存键强制绑定 角色 × 部门 × 密级 × 语料版本，杜绝跨密级串缓存；制度变更或模型切换时 O(1) 全局失效。
      </p>

      <div class="fp-progress-row">
        <div class="honey-progress-track">
          <div class="honey-progress-fill" :style="{ width: `${Math.max(12, Math.min(100, cacheStats.hitRatePct || 0))}%` }"></div>
        </div>
        <span class="fp-progress-txt num">
          {{ cacheStats.hits }} 命中 / {{ cacheStats.misses }} 穿透 · 节约 ≈ ¥{{ Number(cacheStats.savedCostCny || 0).toFixed(4) }} · 活跃键 {{ cacheStats.activeEntries }}
        </span>
      </div>
    </section>

    <!-- ③ 趋势与密级图表区（实时响应三主题切换） -->
    <section class="chart-grid">
      <div class="gov-card chart-box">
        <div ref="trendChartEl" style="width: 100%; height: 274px"></div>
      </div>
      <div class="gov-card chart-box">
        <div ref="pieChartEl" style="width: 100%; height: 274px"></div>
      </div>
    </section>

    <!-- ④ 底部授权制度速览与最近合规会话 -->
    <section class="bottom-grid">
      <div class="gov-card ledger-card">
        <div class="card-head">
          <h3>当前可查阅制度（<span class="num">{{ visibleDocs.length }}</span> 份）</h3>
          <el-button link type="primary" @click="router.push('/documents')">查看全部 →</el-button>
        </div>
        <div class="ledger-rows">
          <div v-for="d in visibleDocs" :key="d.id" class="ledger-row" @click="router.push('/documents')">
            <div class="row-main">
              <div class="row-title">《{{ d.title }}》</div>
              <div class="row-sub">
                <span class="mono">{{ d.docCode }}</span> · {{ d.departmentLabel }} · <span class="num">{{ d.chunkCount }}</span> 条切片
              </div>
            </div>
            <span class="mini-pill mono" :class="`security-badge-${d.securityLevel}`">
              {{ d.securityCode }}
            </span>
          </div>
        </div>
      </div>

      <div class="gov-card ledger-card">
        <div class="card-head">
          <h3>最近合规问答会话</h3>
          <el-button link type="primary" @click="router.push('/chat')">进入对话台 →</el-button>
        </div>
        <div v-if="recentSessions.length === 0" class="empty-tip">
          暂无历史会话，点击上方“发起合规问答”开启首次检索与多轮追问。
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
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
import { cacheApi, dashboardApi } from '@/api/client'
import { useAuthStore } from '@/stores/auth'
import { useThemeStore } from '@/stores/theme'

const router = useRouter()
const auth = useAuthStore()
const theme = useThemeStore()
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

function getChartTheme() {
  if (theme.mode === 'dark') {
    return {
      title: '#e4e9f2',
      sub: '#8c98ab',
      axisLine: '#2e3748',
      splitLine: '#232a38',
      tooltipBg: '#0e1117',
      tooltipText: '#e4e9f2',
      line: '#6098d8',
      areaTop: 'rgba(96, 152, 216, 0.25)',
      areaBot: 'rgba(96, 152, 216, 0.02)',
      bar: '#e5a96b',
      pieBorder: '#191e27',
      pieColors: ['#5bc899', '#6098d8', '#ee7d78']
    }
  }
  if (theme.mode === 'clean') {
    return {
      title: '#18202c',
      sub: '#6c7a8e',
      axisLine: '#e4e7ed',
      splitLine: '#f0f2f5',
      tooltipBg: '#18202c',
      tooltipText: '#ffffff',
      line: '#254673',
      areaTop: 'rgba(37, 70, 115, 0.14)',
      areaBot: 'rgba(37, 70, 115, 0.01)',
      bar: '#be2e2a',
      pieBorder: '#ffffff',
      pieColors: ['#166f4c', '#254673', '#be2e2a']
    }
  }
  return {
    title: '#3d2c22',
    sub: '#8c7364',
    axisLine: '#efe0cc',
    splitLine: '#f5eadb',
    tooltipBg: '#3d2c22',
    tooltipText: '#fffdf9',
    line: '#df6a45',
    areaTop: 'rgba(223, 106, 69, 0.24)',
    areaBot: 'rgba(252, 231, 174, 0.03)',
    bar: '#f0b865',
    pieBorder: '#fffdf9',
    pieColors: ['#2ea376', '#f2a950', '#df6a45']
  }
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
  const ct = getChartTheme()
  if (trendChartEl.value && overview.value?.trend) {
    if (!trendChart) trendChart = echarts.init(trendChartEl.value)
    const t = overview.value.trend
    trendChart.setOption({
      title: {
        text: '近 7 日合规问答与拦截趋势',
        textStyle: { fontSize: 14.5, fontWeight: 700, color: ct.title }
      },
      tooltip: {
        trigger: 'axis',
        backgroundColor: ct.tooltipBg,
        borderColor: ct.tooltipBg,
        textStyle: { color: ct.tooltipText, fontSize: 12 }
      },
      legend: { right: 0, top: 2, textStyle: { color: ct.sub, fontSize: 12 } },
      grid: { left: 38, right: 16, bottom: 28, top: 48 },
      xAxis: {
        type: 'category',
        data: t.dates,
        axisLine: { lineStyle: { color: ct.axisLine } },
        axisLabel: { color: ct.sub, fontSize: 11.5 }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        splitLine: { lineStyle: { color: ct.splitLine, type: 'dashed' } },
        axisLabel: { color: ct.sub, fontSize: 11.5 }
      },
      series: [
        {
          name: '总问答量',
          type: 'line',
          smooth: 0.35,
          symbolSize: 6,
          lineStyle: { width: 2.5, color: ct.line },
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: ct.areaTop },
              { offset: 1, color: ct.areaBot }
            ])
          },
          itemStyle: { color: ct.line, borderWidth: 2, borderColor: ct.pieBorder },
          data: t.total
        },
        {
          name: '合规拒答 / 拦截',
          type: 'bar',
          barMaxWidth: 18,
          itemStyle: { color: ct.bar, borderRadius: [6, 6, 2, 2] },
          data: t.refused
        }
      ]
    }, true)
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
          textStyle: { fontSize: 14.5, fontWeight: 700, color: ct.title }
        },
        {
          text: `${totalDocs}`,
          subtext: '授权制度(份)',
          left: '25%',
          top: '44%',
          textAlign: 'center',
          textStyle: { fontSize: 23, fontWeight: 800, color: ct.title },
          subtextStyle: { fontSize: 11, color: ct.sub }
        }
      ],
      tooltip: {
        trigger: 'item',
        backgroundColor: ct.tooltipBg,
        borderColor: ct.tooltipBg,
        textStyle: { color: ct.tooltipText, fontSize: 12 },
        formatter: '{b}：{c} 份 ({d}%)'
      },
      legend: {
        orient: 'vertical',
        right: 6,
        top: 'middle',
        itemGap: 14,
        itemWidth: 11,
        itemHeight: 11,
        icon: 'circle',
        textStyle: { color: ct.title, fontSize: 12 },
        formatter: (name: string) => `${name}  ${countMap.get(name) ?? 0} 份`
      },
      series: [
        {
          type: 'pie',
          radius: ['44%', '62%'],
          center: ['26%', '54%'],
          itemStyle: { borderRadius: 6, borderColor: ct.pieBorder, borderWidth: 3 },
          label: { show: false },
          labelLine: { show: false },
          emphasis: { scale: true, scaleSize: 4 },
          color: ct.pieColors,
          data: dist
        }
      ]
    }, true)
  }
}

watch(() => theme.mode, () => {
  renderCharts()
})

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
  gap: 18px;
}

.story-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  padding: 2px 4px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.header-title-row {
  display: flex;
  align-items: center;
  gap: 7px;
}

.header-title-row h2 {
  font-size: 21px;
  font-weight: 800;
  margin: 0;
  color: var(--ink-primary);
}

.sparkle-star {
  width: 18px;
  height: 18px;
}

.header-sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--ink-secondary);
}

.header-status-box {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 7px;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--bg-surface);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  padding: 4px 13px;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink-primary);
  box-shadow: var(--shadow-card);
}

.star-mini {
  width: 14px;
  height: 14px;
}

.segment-bars {
  display: flex;
  gap: 5px;
  padding-right: 4px;
}

.seg {
  width: 24px;
  height: 5px;
  border-radius: 999px;
}

.seg-theme-storybook .seg-1 { background: #f5cd6d; }
.seg-theme-storybook .seg-2 { background: #f2b55c; }
.seg-theme-storybook .seg-3 { background: #ee9d51; }
.seg-theme-storybook .seg-4 { background: #e7834a; }
.seg-theme-storybook .seg-5 { background: #df6a45; }

.seg-theme-clean .seg-1 { background: #cbd8ea; }
.seg-theme-clean .seg-2 { background: #9db7d9; }
.seg-theme-clean .seg-3 { background: #6b91c2; }
.seg-theme-clean .seg-4 { background: #416a9f; }
.seg-theme-clean .seg-5 { background: #254673; }

.seg-theme-dark .seg-1 { background: #2d4461; }
.seg-theme-dark .seg-2 { background: #3b5c84; }
.seg-theme-dark .seg-3 { background: #4b74a6; }
.seg-theme-dark .seg-4 { background: #5a8bc6; }
.seg-theme-dark .seg-5 { background: #5bc899; }

.section-wrap {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 4px;
}

.sec-left {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14.5px;
  font-weight: 700;
  color: var(--ink-primary);
}

.step-num {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--coral-tint);
  border: 1px solid var(--coral-border);
  color: var(--coral);
  font-size: 12px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sec-hint {
  font-size: 12px;
  color: var(--ink-muted);
}

.story-card-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.flow-card {
  padding: 16px 16px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  cursor: pointer;
}

.flow-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-card-hover);
  border-color: var(--border-toasted);
}

.flow-card:active {
  transform: translateY(-1px) scale(0.99);
}

.fc-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.check-circle {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--mint-tint);
  border: 1px solid var(--mint-border);
  color: var(--mint);
  font-size: 12.5px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.fc-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--mint);
}

.state-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--mint);
}

.fc-title {
  margin: 2px 0 0;
  font-size: 15.5px;
  font-weight: 800;
}

.fc-tag {
  align-self: flex-start;
  font-size: 11.5px;
  font-weight: 600;
  padding: 2px 10px;
  border-radius: var(--radius-pill);
}

.tag-butter { background: var(--butter-tint); color: var(--butter-ink); border: 1px solid var(--butter-border); }
.tag-peach { background: var(--peach-tint); color: var(--peach); border: 1px solid var(--peach-border); }
.tag-mint { background: var(--mint-tint); color: var(--mint); border: 1px solid var(--mint-border); }
.tag-lavender { background: var(--lavender-tint); color: var(--lavender); border: 1px solid var(--lavender-border); }

.fc-well {
  border-radius: var(--radius-md);
  padding: 12px 13px;
  min-height: 76px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  background: var(--bg-well-primary);
  border: 1px solid var(--border-well-primary);
}

.well-big {
  font-size: 18px;
  font-weight: 800;
  color: var(--ink-well-title);
}

.well-desc {
  font-size: 12px;
  color: var(--ink-well-sub);
  line-height: 1.5;
}

.fc-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 4px;
  font-size: 12px;
}

.fc-meta {
  color: var(--ink-muted);
}

.fc-link {
  font-weight: 700;
}

.link-coral { color: var(--coral); }
.link-mint { color: var(--mint); }
.link-lavender { color: var(--lavender); }

.finops-panel {
  padding: 18px 20px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fp-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.fp-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 14.5px;
  font-weight: 800;
  color: var(--ink-primary);
}

.diamond-star {
  width: 14px;
  height: 14px;
}

.fp-ver {
  font-size: 12px;
  color: var(--ink-muted);
}

.fp-mid {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.fp-actions-left,
.fp-actions-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.stat-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid;
}

.badge-mint { background: var(--mint-tint); border-color: var(--mint-border); color: var(--mint); }
.badge-butter { background: var(--butter-tint); border-color: var(--butter-border); color: var(--butter-ink); }
.badge-sky { background: var(--sky-tint); border-color: var(--sky-border); color: var(--sky); }
.badge-rose { background: var(--rose-tint); border-color: var(--rose-border); color: var(--rose); }

.fp-note {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-muted);
}

.fp-progress-row {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.fp-progress-row .honey-progress-track {
  flex: 1;
  min-width: 180px;
}

.fp-progress-txt {
  font-size: 12px;
  color: var(--ink-secondary);
  white-space: nowrap;
}

.chart-grid {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 16px;
}

.chart-box {
  padding: 18px 20px;
}

.bottom-grid {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 16px;
}

.ledger-card {
  padding: 18px 20px 14px;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 10px;
  margin-bottom: 6px;
  border-bottom: 1px var(--border-divider-style) var(--border-caramel);
}

.card-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 800;
}

.ledger-rows {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ledger-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: var(--radius-md);
  border: 1px solid transparent;
  cursor: pointer;
  transition: background-color 160ms ease, border-color 160ms ease, transform 180ms var(--ease-spring);
}

.ledger-row:hover {
  background: var(--bg-warm);
  border-color: var(--border-caramel);
  transform: translateX(2px);
}

.row-title {
  font-size: 13.5px;
  font-weight: 700;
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

.mini-pill {
  font-size: 11px;
  padding: 2px 10px;
  flex-shrink: 0;
}

.empty-tip {
  padding: 32px 12px;
  text-align: center;
  color: var(--ink-muted);
  font-size: 13px;
}

@media (max-width: 1200px) {
  .story-card-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .chart-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}
</style>
