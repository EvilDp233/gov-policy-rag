<template>
  <div class="review-grid">
    <!-- 左侧：待审文件录入与历史台账 -->
    <div class="left-col">
      <div class="gov-card form-card">
        <div class="card-head">
          <h3>双引擎合同 / 采购合规审查</h3>
          <el-tag size="small" type="primary" effect="plain">硬规则 + 授权制度 RAG + AI 语义</el-tag>
        </div>

        <div class="sample-bar">
          <span class="sample-label">一键填入高仿真草案：</span>
          <el-button size="small" plain type="danger" @click="fillSample(1)">68万采购合同（多处红线）</el-button>
          <el-button size="small" plain type="warning" @click="fillSample(2)">520万维保框架协议</el-button>
        </div>

        <el-form :model="form" label-position="top" size="default">
          <el-form-item label="待审文件名称" required>
            <el-input v-model="form.title" placeholder="例如：某信息化平台二期采购合同（草案）" />
          </el-form-item>

          <div class="inline-2">
            <el-form-item label="业务类型">
              <el-select v-model="form.docType" style="width: 100%">
                <el-option label="采购合同" value="采购合同" />
                <el-option label="招标文件" value="招标文件" />
                <el-option label="外包服务协议" value="外包服务协议" />
                <el-option label="资金付款审批单" value="资金付款审批单" />
              </el-select>
            </el-form-item>
            <el-form-item label="AI 思考深度">
              <el-select v-model="form.thinkingLevel" style="width: 100%">
                <el-option label="关闭（极速）" value="off" />
                <el-option label="低（轻量）" value="low" />
                <el-option label="中（推荐）" value="medium" />
                <el-option label="高（深度交叉核验）" value="high" />
              </el-select>
            </el-form-item>
          </div>

          <el-form-item label="上传合同文件（可选，支持 .pdf / .docx / .md / .txt）">
            <input type="file" accept=".pdf,.docx,.md,.txt" @change="onFileChange" />
          </el-form-item>

          <el-form-item label="或直接粘贴待审合同 / 采购条款正文">
            <el-input
              v-model="form.contentText"
              type="textarea"
              :rows="8"
              placeholder="粘贴拟签合同条款（含金额、采购方式、保证金比例、付款账户、数据安全条款等）..."
            />
          </el-form-item>

          <el-button type="primary" :loading="analyzing" style="width: 100%" size="large" @click="submitReview">
            启动双引擎合规风险扫描
          </el-button>
        </el-form>
      </div>

      <div class="gov-card history-card">
        <div class="card-head">
          <h4>历史审查台账（{{ historyList.length }}）</h4>
        </div>
        <div v-if="historyList.length === 0" class="empty-mini">暂无历史审查记录</div>
        <div v-else class="history-list">
          <div
            v-for="item in historyList"
            :key="item.id"
            class="history-item"
            :class="{ active: currentReview?.id === item.id }"
            @click="loadDetail(item.id)"
          >
            <div>
              <div class="hist-title">{{ item.title }}</div>
              <div class="hist-sub">{{ item.docType }} · 得分 {{ item.complianceScore }} · {{ formatTime(item.createdAt) }}</div>
            </div>
            <el-tag :type="riskTag(item.overallRiskLevel)" size="small">{{ item.overallRiskLevel }}</el-tag>
          </div>
        </div>
      </div>
    </div>

    <!-- 右侧：结构化审查结果与风险清单 -->
    <div class="gov-card report-panel">
      <div v-if="!currentReview" class="report-empty">
        <h3>待生成合规审查报告</h3>
        <p>
          点击左侧 <strong>“68万采购合同（多处红线）”</strong> 或上传你自己的合同草案，系统将依次执行：
          <br />1. PII 自动脱敏（保护个人手机号/身份证/银行卡不外泄）
          <br />2. <strong>确定性硬规则引擎</strong>（刚性校验公开招标门槛、10% 履约保证金上限、对公账户、联合会签、DLP 防泄漏红线）
          <br />3. <strong>授权制度 RAG + DeepSeek 语义审查</strong>（深挖隐性霸王条款、付款倒挂与权责不对等风险）
        </p>
      </div>

      <div v-else class="report-content">
        <div class="report-top">
          <div>
            <h3>{{ currentReview.title }}</h3>
            <div class="report-meta">
              类型：{{ currentReview.docType }}
              <span v-if="currentReview.detectedAmountWan"> · 识别金额：<strong>{{ currentReview.detectedAmountWan }} 万元</strong></span>
              · 引擎：{{ currentReview.llmProvider }} · {{ currentReview.latencyMs }}ms
            </div>
          </div>
          <el-button type="success" plain @click="downloadReport(currentReview.id)">导出 HTML 审查报告</el-button>
        </div>

        <div class="score-banner">
          <div class="score-circle" :class="`risk-bg-${currentReview.overallRiskLevel}`">
            <div class="score-num">{{ currentReview.complianceScore }}</div>
            <div class="score-lbl">合规得分</div>
          </div>
          <div class="score-stats">
            <div class="risk-pills">
              <el-tag type="danger" effect="dark">高风险 {{ currentReview.highRiskCount }} 项</el-tag>
              <el-tag type="warning" effect="dark">中风险 {{ currentReview.mediumRiskCount }} 项</el-tag>
              <el-tag type="success" effect="plain">低风险 {{ currentReview.lowRiskCount }} 项</el-tag>
            </div>
            <div class="summary-text">{{ currentReview.summary }}</div>
          </div>
        </div>

        <h4 class="sec-title">逐条风险清单与修订建议（共 {{ (currentReview.findings || []).length }} 项）</h4>
        <div class="finding-list">
          <div
            v-for="(f, idx) in currentReview.findings || []"
            :key="idx"
            class="finding-card"
            :class="`sev-${f.severity}`"
          >
            <div class="finding-head">
              <el-tag :type="riskTag(f.severity)" size="small" effect="dark">{{ sevLabel(f.severity) }}</el-tag>
              <el-tag :type="f.source === 'RULE_ENGINE' ? 'primary' : 'info'" size="small" effect="plain">
                {{ f.source === 'RULE_ENGINE' ? '确定性硬规则' : 'AI 语义审查' }}
              </el-tag>
              <span class="finding-cat">{{ f.category }}</span>
              <span class="finding-id">{{ f.rule_id }}</span>
            </div>
            <div class="finding-title">{{ f.title }}</div>
            <div class="finding-row"><strong>原文定位：</strong>{{ f.evidence }}</div>
            <div class="finding-row"><strong>制度依据：</strong>{{ f.policy_ref }}</div>
            <div class="finding-row sug"><strong>修订建议：</strong>{{ f.suggestion }}</div>
          </div>
        </div>

        <div v-if="(currentReview.matchedCitations || []).length" class="ref-section">
          <h4 class="sec-title">本次审查关联的企业授权制度条款</h4>
          <div class="ref-chips">
            <el-tag v-for="c in currentReview.matchedCitations" :key="c.chunk_id" size="small" type="info" effect="plain">
              《{{ c.doc_title }}》{{ c.article_no }} ({{ (c.score * 100).toFixed(0) }}%)
            </el-tag>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { reviewApi } from '@/api/client'

const analyzing = ref(false)
const selectedFile = ref<File | null>(null)
const historyList = ref<any[]>([])
const currentReview = ref<any>(null)

const form = ref({
  title: '',
  docType: '采购合同',
  thinkingLevel: 'medium',
  contentText: ''
})

function fillSample(idx: 1 | 2) {
  if (idx === 1) {
    form.value.title = '某信息化平台二期采购合同（草案）'
    form.value.docType = '采购合同'
    form.value.contentText =
`第一条 项目与金额
甲方委托乙方实施某信息化平台二期开发与部署，合同总金额为68万元（人民币陆拾捌万元整）。因项目上线工期紧迫，双方同意采用部门询价采购方式直接采购，不再履行公开招标程序，必要时可拆分为两份34万元合同分批签署。

第二条 履约保证金与付款方式
1. 乙方须在签约后3日内缴纳履约保证金15%，为便于快速核账，请直接转入项目经办人个人账户（联系人手机号13812345678）。
2. 合同签署后3个工作日内甲方预付合同总金额的70%，余款在乙方提交代码包后5日内结清；若甲方超过5个工作日未书面提出异议，即自动视为项目终验合格。

第三条 数据与研发协作
开发与测试期间，为加快进度，乙方可将甲方内部业务表结构、历史制度文档及核心源代码直接上传至外部公网大模型辅助生成与调试代码。

第四条 责任限制
乙方在任何情况下因软件缺陷或数据泄露所承担的最高赔偿责任不超过本合同总额的5%。`
  } else {
    form.value.title = '2026年度集团数据中心维保服务框架协议（草案）'
    form.value.docType = '外包服务协议'
    form.value.contentText =
`第一条 协议范围与合同总额
本协议为2026年度集团核心数据中心硬件与数据库维保框架协议，年度合同总额为520万元。甲方经业务部门经理签字确认即可生效并启动付款，无需另行报审。

第二条 付款与票据
甲方按季度支付服务费，每季度130万元。乙方可先行出具手写收据作为付款凭证，年底统一补开发票。

第三条 运维安全与免责
乙方运维工程师可使用个人U盘拷贝生产库日志带回分析。因第三方云厂商或不可预见的运维操作失误导致业务中断的，乙方免于承担一切违约及赔偿责任。`
  }
}

function onFileChange(e: Event) {
  const target = e.target as HTMLInputElement
  selectedFile.value = target.files?.[0] || null
  if (selectedFile.value && !form.value.title) {
    form.value.title = selectedFile.value.name.replace(/\.[^.]+$/, '')
  }
}

function riskTag(lv: string) {
  return lv === 'HIGH' ? 'danger' : lv === 'MEDIUM' ? 'warning' : 'success'
}

function sevLabel(lv: string) {
  return lv === 'HIGH' ? '高风险' : lv === 'MEDIUM' ? '中风险' : '低风险'
}

function formatTime(v: string) {
  return v ? String(v).replace('T', ' ').slice(0, 16) : ''
}

async function loadHistory() {
  historyList.value = await reviewApi.list()
  if (historyList.value.length && !currentReview.value) {
    await loadDetail(historyList.value[0].id)
  }
}

async function loadDetail(id: number) {
  currentReview.value = await reviewApi.detail(id)
}

async function submitReview() {
  if (!form.value.title.trim()) {
    ElMessage.warning('请填写待审文件名称')
    return
  }
  if (!form.value.contentText.trim() && !selectedFile.value) {
    ElMessage.warning('请上传合同文件或粘贴待审正文')
    return
  }
  const fd = new FormData()
  fd.append('title', form.value.title.trim())
  fd.append('docType', form.value.docType)
  fd.append('thinkingLevel', form.value.thinkingLevel)
  if (form.value.contentText.trim()) fd.append('contentText', form.value.contentText.trim())
  if (selectedFile.value) fd.append('file', selectedFile.value)

  analyzing.value = true
  try {
    currentReview.value = await reviewApi.analyze(fd)
    ElMessage.success(`审查完成！综合得分 ${currentReview.value.complianceScore} 分`)
    await loadHistory()
  } finally {
    analyzing.value = false
  }
}

async function downloadReport(id: number) {
  const resp = await reviewApi.exportHtml(id)
  const blob = new Blob([resp.data], { type: 'text/html;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `govrag-compliance-review-${id}.html`
  a.click()
  URL.revokeObjectURL(url)
}

onMounted(loadHistory)
</script>

<style scoped>
.review-grid {
  display: grid;
  grid-template-columns: 440px 1fr;
  gap: 16px;
  align-items: start;
}
.left-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.form-card, .history-card, .report-panel {
  padding: 18px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.card-head h3, .card-head h4 {
  margin: 0;
  font-size: 15.5px;
}
.sample-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 14px;
  padding: 8px 10px;
  background: #f8fafc;
  border-radius: 8px;
  border: 1px dashed #cbd5e1;
}
.sample-label {
  font-size: 12px;
  color: #64748b;
}
.inline-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.history-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 260px;
  overflow-y: auto;
}
.history-item {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 9px 11px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  cursor: pointer;
}
.history-item.active, .history-item:hover {
  border-color: #2563eb;
  background: #eff6ff;
}
.hist-title {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
}
.hist-sub {
  font-size: 11.5px;
  color: #64748b;
  margin-top: 3px;
}
.empty-mini {
  text-align: center;
  padding: 18px;
  color: #94a3b8;
  font-size: 12.5px;
}
.report-empty {
  padding: 46px 28px;
  text-align: center;
  color: #64748b;
  line-height: 1.9;
}
.report-empty h3 {
  color: #0f172a;
}
.report-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}
.report-top h3 {
  margin: 0 0 4px;
}
.report-meta {
  font-size: 12.5px;
  color: #64748b;
}
.score-banner {
  display: flex;
  gap: 18px;
  align-items: center;
  padding: 16px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  margin-bottom: 18px;
}
.score-circle {
  width: 82px;
  height: 82px;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #fff;
  flex-shrink: 0;
}
.risk-bg-HIGH { background: linear-gradient(135deg, #dc2626, #ef4444); }
.risk-bg-MEDIUM { background: linear-gradient(135deg, #d97706, #f59e0b); }
.risk-bg-LOW { background: linear-gradient(135deg, #059669, #10b981); }
.score-num {
  font-size: 26px;
  font-weight: 800;
  line-height: 1;
}
.score-lbl {
  font-size: 11px;
  margin-top: 4px;
}
.risk-pills {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}
.summary-text {
  font-size: 13.5px;
  color: #334155;
  line-height: 1.65;
}
.sec-title {
  margin: 14px 0 10px;
  font-size: 14.5px;
  color: #0f172a;
}
.finding-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.finding-card {
  border: 1px solid #e2e8f0;
  border-left: 4px solid #2563eb;
  border-radius: 8px;
  padding: 12px 14px;
  background: #fff;
}
.sev-HIGH { border-left-color: #dc2626; background: #fffafa; }
.sev-MEDIUM { border-left-color: #d97706; background: #fffdf5; }
.sev-LOW { border-left-color: #10b981; background: #f8fffc; }
.finding-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.finding-cat {
  font-size: 12px;
  color: #475569;
  font-weight: 600;
}
.finding-id {
  margin-left: auto;
  font-size: 11.5px;
  color: #94a3b8;
  font-family: Consolas, monospace;
}
.finding-title {
  font-size: 14px;
  font-weight: 700;
  color: #0f172a;
  margin-bottom: 6px;
}
.finding-row {
  font-size: 12.8px;
  line-height: 1.65;
  color: #334155;
  margin-top: 4px;
}
.finding-row.sug {
  color: #1e40af;
}
.ref-section {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px dashed #cbd5e1;
}
.ref-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
