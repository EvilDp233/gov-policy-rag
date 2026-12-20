<template>
  <div class="audit-page">
    <div class="kpi-grid">
      <div class="gov-card kpi-card">
        <div class="kpi-label">累计合规问答</div>
        <div class="kpi-val">{{ stats.totalQueries }}</div>
      </div>
      <div class="gov-card kpi-card">
        <div class="kpi-label">PII 自动脱敏拦截</div>
        <div class="kpi-val warn">{{ stats.desensitizedCount }}</div>
      </div>
      <div class="gov-card kpi-card">
        <div class="kpi-label">越权 / 防幻觉拒答</div>
        <div class="kpi-val danger">{{ stats.refusedCount }}</div>
      </div>
      <div class="gov-card kpi-card">
        <div class="kpi-label">平均耗时 / 缓存命中 / 慢查询</div>
        <div class="kpi-val">{{ stats.avgLatencyMs }} ms</div>
        <div class="kpi-sub">⚡ 缓存 {{ stats.cacheHitCount || 0 }} 次 · 慢查询 {{ stats.slowQueryCount || 0 }} 次</div>
      </div>
    </div>

    <div class="gov-card table-card">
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
          <el-button type="primary" plain @click="loadLogs">查询</el-button>
        </div>

        <el-button type="success" plain @click="exportCsv">导出审计 CSV</el-button>
      </div>

      <el-table :data="records" v-loading="loading" stripe border size="small">
        <el-table-column prop="traceId" label="TraceId" width="165" />
        <el-table-column prop="username" label="账号" width="105" />
        <el-table-column prop="departmentLabel" label="部门" width="115" />
        <el-table-column label="密级" width="105">
          <template #default="{ row }">
            <el-tag :class="`security-badge-${row.clearanceLevel}`" size="small" effect="plain">
              {{ row.clearanceLevel === 3 ? '机密' : row.clearanceLevel === 2 ? '内部' : '公开' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="questionMasked" label="脱敏后提问（不存明文 PII）" min-width="250" show-overflow-tooltip />
        <el-table-column label="脱敏状态" width="125">
          <template #default="{ row }">
            <el-tag v-if="row.desensitized" type="warning" size="small">{{ row.desensitizeTypes }}</el-tag>
            <span v-else style="color: #94a3b8">-</span>
          </template>
        </el-table-column>
        <el-table-column label="结果状态" width="145">
          <template #default="{ row }">
            <div style="display: flex; gap: 4px; flex-wrap: wrap">
              <el-tag :type="row.refused ? 'danger' : 'success'" size="small">
                {{ row.refused ? '合规拒答' : '溯源作答' }}
              </el-tag>
              <el-tag v-if="row.cacheHit" type="success" size="small" effect="dark">⚡缓存</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="用户反馈" width="120">
          <template #default="{ row }">
            <el-tooltip v-if="row.feedback" :content="row.feedbackNote || '无备注'" placement="top">
              <el-tag :type="row.feedback === 'UP' ? 'success' : 'danger'" size="small">
                {{ row.feedback === 'UP' ? '👍 准确' : '👎 纠错' }}
              </el-tag>
            </el-tooltip>
            <span v-else style="color: #94a3b8">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="retrievalStrategy" label="策略" width="115" />
        <el-table-column label="思考 / Token" width="125" align="right">
          <template #default="{ row }">
            <span>{{ row.thinkingLevel || '-' }} / {{ row.totalTokens || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="耗时(ms)" width="115" align="right">
          <template #default="{ row }">
            <span :style="{ color: row.slowQuery ? '#dc2626' : '#0f172a', fontWeight: row.slowQuery ? 700 : 400 }">
              {{ row.latencyMs }}
            </span>
            <el-tag v-if="row.slowQuery" type="danger" size="small" effect="plain" style="margin-left: 4px">慢</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="时间" width="165" />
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
    </div>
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
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.kpi-card {
  padding: 18px 20px;
}
.kpi-label {
  font-size: 13px;
  color: #64748b;
}
.kpi-val {
  font-size: 28px;
  font-weight: 700;
  margin-top: 8px;
  color: #0f172a;
}
.kpi-val.warn {
  color: #d97706;
}
.kpi-val.danger {
  color: #dc2626;
}
.kpi-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #64748b;
}
.table-card {
  padding: 18px;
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
.pager {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
</style>
