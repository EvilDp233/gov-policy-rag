<template>
  <div class="audit-page">
    <!-- 四枚柔润粉彩审计指标卡 -->
    <section class="audit-kpi-grid">
      <div class="gov-card ak-card">
        <div class="ak-label">累计合规问答</div>
        <div class="ak-val num">{{ stats.totalQueries }}</div>
        <div class="ak-sub num">今日新增 {{ stats.todayQueries }} 次</div>
      </div>
      <div class="gov-card ak-card ak-butter">
        <div class="ak-label">PII 自动脱敏保护</div>
        <div class="ak-val num">{{ stats.desensitizedCount }}</div>
        <div class="ak-sub">敏感明文不落库、不出域</div>
      </div>
      <div class="gov-card ak-card ak-rose">
        <div class="ak-label">越权 / 防幻觉拒答</div>
        <div class="ak-val num">{{ stats.refusedCount }}</div>
        <div class="ak-sub">低置信度与跨密级刚性拦截</div>
      </div>
      <div class="gov-card ak-card ak-mint">
        <div class="ak-label">平均端到端耗时</div>
        <div class="ak-val num">{{ stats.avgLatencyMs }}<span class="ak-unit"> ms</span></div>
        <div class="ak-sub num">缓存命中 {{ stats.cacheHitCount || 0 }} 次 · 慢查询 {{ stats.slowQueryCount || 0 }} 次</div>
      </div>
    </section>

    <section class="gov-card table-card">
      <div class="toolbar">
        <div class="filters">
          <el-input v-model="filters.keyword" placeholder="搜索脱敏提问或 TraceId" clearable style="width: 240px" @keyup.enter="loadLogs" />
          <el-select v-model="filters.username" placeholder="提问账号" clearable style="width: 140px" @change="loadLogs">
            <el-option label="emp_zhang" value="emp_zhang" />
            <el-option label="mgr_li" value="mgr_li" />
            <el-option label="fin_admin" value="fin_admin" />
          </el-select>
          <el-select v-model="filters.refused" placeholder="是否拒答" clearable style="width: 120px" @change="loadLogs">
            <el-option label="已拒答" :value="true" />
            <el-option label="正常作答" :value="false" />
          </el-select>
          <el-select v-model="filters.desensitized" placeholder="触发脱敏" clearable style="width: 120px" @change="loadLogs">
            <el-option label="已脱敏" :value="true" />
            <el-option label="无敏感词" :value="false" />
          </el-select>
          <el-button class="btn-butter" @click="loadLogs">查询</el-button>
        </div>

        <el-button type="primary" @click="exportCsv">导出审计 CSV</el-button>
      </div>

      <el-table :data="records" v-loading="loading" stripe border size="small">
        <el-table-column prop="traceId" label="TraceId" width="165">
          <template #default="{ row }">
            <span class="mono">{{ row.traceId }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="账号" width="105">
          <template #default="{ row }">
            <span class="mono">{{ row.username }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="departmentLabel" label="部门" width="115" />
        <el-table-column label="密级" width="90">
          <template #default="{ row }">
            <el-tag :class="`security-badge-${row.clearanceLevel}`" size="small" effect="plain">
              {{ row.clearanceLevel === 3 ? '机密' : row.clearanceLevel === 2 ? '内部' : '公开' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="questionMasked" label="脱敏后提问（不存明文 PII）" min-width="240" show-overflow-tooltip />
        <el-table-column label="脱敏状态" width="120">
          <template #default="{ row }">
            <el-tag v-if="row.desensitized" type="warning" size="small">{{ row.desensitizeTypes }}</el-tag>
            <span v-else class="muted-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column label="结果状态" width="152">
          <template #default="{ row }">
            <div class="cell-tags">
              <el-tag :type="row.refused ? 'danger' : 'success'" size="small">
                {{ row.refused ? '合规拒答' : '溯源作答' }}
              </el-tag>
              <span v-if="row.cacheHit" class="cache-pill">缓存命中</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="用户复核" width="105">
          <template #default="{ row }">
            <el-tooltip v-if="row.feedback" :content="row.feedbackNote || '无备注'" placement="top">
              <el-tag :type="row.feedback === 'UP' ? 'success' : 'danger'" size="small">
                {{ row.feedback === 'UP' ? '准确' : '纠错' }}
              </el-tag>
            </el-tooltip>
            <span v-else class="muted-dash">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="retrievalStrategy" label="策略" width="112">
          <template #default="{ row }">
            <span class="mono">{{ row.retrievalStrategy }}</span>
          </template>
        </el-table-column>
        <el-table-column label="思考 / Token" width="122" align="right">
          <template #default="{ row }">
            <span class="mono num">{{ row.thinkingLevel || '-' }} / {{ row.totalTokens || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="耗时(ms)" width="112" align="right">
          <template #default="{ row }">
            <span class="mono num" :class="{ 'slow-val': row.slowQuery }">
              {{ row.latencyMs }}
            </span>
            <span v-if="row.slowQuery" class="slow-pill">慢</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="时间" width="162">
          <template #default="{ row }">
            <span class="mono num">{{ row.createdAt ? String(row.createdAt).replace('T', ' ').slice(0, 19) : '' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          :page-size="size"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="loadLogs"
        />
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { auditApi } from '@/api/client'

const loading = ref(false)
const page = ref(1)
const size = ref(15)
const total = ref(0)
const records = ref<any[]>([])
const stats = ref({
  totalQueries: 0,
  todayQueries: 0,
  desensitizedCount: 0,
  refusedCount: 0,
  cacheHitCount: 0,
  slowQueryCount: 0,
  avgLatencyMs: 0
})
const filters = ref<{ keyword: string; username?: string; refused?: boolean; desensitized?: boolean }>({
  keyword: ''
})

async function loadStats() {
  stats.value = await auditApi.stats()
}

async function loadLogs() {
  loading.value = true
  try {
    const res = await auditApi.logs({
      page: page.value,
      size: size.value,
      keyword: filters.value.keyword || undefined,
      username: filters.value.username || undefined,
      refused: filters.value.refused,
      desensitized: filters.value.desensitized
    })
    total.value = res.total
    records.value = res.records
  } finally {
    loading.value = false
  }
}

async function exportCsv() {
  const resp = await auditApi.exportCsv({
    keyword: filters.value.keyword || undefined,
    username: filters.value.username || undefined,
    refused: filters.value.refused,
    desensitized: filters.value.desensitized
  })
  const blob = new Blob([resp.data], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'govrag-audit-logs.csv'
  a.click()
  URL.revokeObjectURL(url)
}

onMounted(() => {
  loadStats()
  loadLogs()
})
</script>

<style scoped>
.audit-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.audit-kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.ak-card {
  padding: 18px 20px;
}

.ak-butter { background: var(--bg-surface); border-color: var(--border-caramel); }
.ak-rose { background: var(--bg-surface); border-color: var(--border-caramel); }
.ak-mint { background: var(--bg-surface); border-color: var(--border-caramel); }

:global(html[data-theme='storybook']) .ak-butter { background: var(--butter-tint); border-color: var(--butter-border); }
:global(html[data-theme='storybook']) .ak-rose { background: var(--rose-tint); border-color: var(--rose-border); }
:global(html[data-theme='storybook']) .ak-mint { background: var(--mint-tint); border-color: var(--mint-border); }

.ak-label {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink-secondary);
}

.ak-val {
  font-size: 28px;
  font-weight: 800;
  margin: 8px 0 4px;
  color: var(--ink-primary);
}

.ak-unit {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-muted);
}

.ak-sub {
  font-size: 12px;
  color: var(--ink-secondary);
}

.table-card {
  padding: 18px 20px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  margin-bottom: 14px;
  flex-wrap: wrap;
  gap: 10px;
}

.filters {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.cell-tags {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
  align-items: center;
}

.cache-pill {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: var(--radius-pill);
  background: var(--mint);
  color: #ffffff;
}

.slow-val {
  color: var(--rose);
  font-weight: 700;
}

.slow-pill {
  margin-left: 4px;
  font-size: 10.5px;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: var(--radius-pill);
  background: var(--rose-tint);
  border: 1px solid var(--rose-border);
  color: var(--rose);
}

.muted-dash {
  color: var(--ink-muted);
}

.pager {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 1100px) {
  .audit-kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
