<template>
  <div class="review-grid">
    <!-- 左栏：暖奶合同录入台与历史案卷 -->
    <div class="left-col">
      <section class="gov-card form-card">
        <div class="card-head">
          <h3>双引擎合同合规排雷</h3>
          <span class="engine-pill">硬规则 + 授权 RAG + AI</span>
        </div>

        <div class="sample-bar">
          <span class="sample-label">仿真草案</span>
          <el-button size="small" plain type="danger" @click="fillSample(1)">68万采购合同（多红线）</el-button>
          <el-button size="small" class="btn-butter" @click="fillSample(2)">520万维保框架协议</el-button>
        </div>

        <el-form :model="form" label-position="top">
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

          <el-form-item label="上传待审附件（.pdf / .docx / .md / .txt）">
            <input type="file" accept=".pdf,.docx,.md,.txt" class="file-input" @change="onFileChange" />
          </el-form-item>

          <el-form-item label="或直接粘贴待审合同 / 采购条款正文">
            <el-input
              v-model="form.contentText"
              type="textarea"
              :rows="8"
              placeholder="粘贴拟签合同条款（含金额、采购方式、保证金比例、付款账户、数据安全条款等）..."
            />
          </el-form-item>

          <el-button type="primary" :loading="analyzing" style="width: 100%; height: 42px" @click="submitReview">
            启动双引擎合规风险扫描
          </el-button>
        </el-form>
      </section>

      <section class="gov-card history-card">
        <div class="card-head">
          <h4>历史审查案卷（<span class="num">{{ historyList.length }}</span>）</h4>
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
            <div class="hist-main">
              <div class="hist-title">{{ item.title }}</div>
              <div class="hist-sub num">{{ item.docType }} · 得分 {{ item.complianceScore }} · {{ formatTime(item.createdAt) }}</div>
            </div>
            <span class="sev-pill mono" :class="`pill-${item.overallRiskLevel}`">{{ item.overallRiskLevel }}</span>
          </div>
        </div>
      </section>
    </div>

    <!-- 右栏：柔和绘本风合规审查报告单 -->
    <section class="gov-card report-panel">
      <div v-if="!currentReview" class="report-empty">
        <BrandSeal :size="54" />
        <h3>合规审查报告待生成</h3>
        <p>
          点选左侧 <strong>“68万采购合同（多红线）”</strong> 或上传你自己的合同草案，系统将温柔又严密地执行三步扫描：
        </p>
        <div class="step-preview">
          <div class="sp-row"><span class="sp-num">1</span><span><strong>PII 双端脱敏</strong>：自动掩码手机号、身份证号、银行卡号后再送审</span></div>
          <div class="sp-row"><span class="sp-num">2</span><span><strong>确定性硬规则引擎</strong>：刚性拦截招标门槛、保证金上限、私对公转账、联合会签红线</span></div>
          <div class="sp-row"><span class="sp-num">3</span><span><strong>授权制度 RAG + AI 深审</strong>：检索当前密级制度条文，深挖隐性霸王条款与权责失衡</span></div>
        </div>
      </div>

      <div v-else class="report-content">
        <div class="report-top">
          <div>
            <h2>{{ currentReview.title }}</h2>
            <div class="report-meta num">
              类型：{{ currentReview.docType }}
              <span v-if="currentReview.detectedAmountWan"> · 识别标的：<strong>{{ currentReview.detectedAmountWan }} 万元</strong></span>
              · <span class="mono">{{ currentReview.llmProvider }}</span> · {{ currentReview.latencyMs }}ms · <span class="mono">{{ currentReview.traceId }}</span>
            </div>
          </div>
          <el-button class="btn-butter" @click="downloadReport(currentReview.id)">导出 HTML 报告</el-button>
        </div>

        <!-- 粉彩圆润综合得分横幅 -->
        <div class="verdict-band">
          <div class="score-pill-box" :class="`score-tone-${currentReview.overallRiskLevel}`">
            <div class="score-num num">{{ currentReview.complianceScore }}<span class="score-max">/100</span></div>
            <div class="score-lbl">{{ riskLabelCn(currentReview.overallRiskLevel) }}</div>
          </div>
          <div class="verdict-summary">
            <div class="risk-counts num">
              <span class="sev-pill pill-HIGH">高风险 {{ currentReview.highRiskCount }} 项</span>
              <span class="sev-pill pill-MEDIUM">中风险 {{ currentReview.mediumRiskCount }} 项</span>
              <span class="sev-pill pill-LOW">低风险 {{ currentReview.lowRiskCount }} 项</span>
            </div>
            <div class="honey-progress-track" style="margin-bottom: 10px">
              <div class="honey-progress-fill" :style="{ width: `${Math.max(8, currentReview.complianceScore || 0)}%` }"></div>
            </div>
            <p class="summary-text">{{ currentReview.summary }}</p>
          </div>
        </div>

        <h4 class="sec-title">逐条风险清单与修订建议（共 <span class="num">{{ (currentReview.findings || []).length }}</span> 项）</h4>
        <div class="finding-list">
          <article
            v-for="(f, idx) in currentReview.findings || []"
            :key="idx"
            class="finding-card"
            :class="`finding-${f.severity}`"
          >
            <div class="finding-head">
              <span class="sev-pill" :class="`pill-${f.severity}`">{{ sevLabel(f.severity) }}</span>
              <span class="src-pill" :class="f.source === 'RULE_ENGINE' ? 'src-rule' : 'src-ai'">
                {{ f.source === 'RULE_ENGINE' ? '确定性硬规则' : 'AI 语义审查' }}
              </span>
              <span class="finding-cat">{{ f.category }}</span>
              <span class="finding-id mono">{{ f.rule_id }}</span>
            </div>
            <div class="finding-title">{{ f.title }}</div>
            <div class="finding-row"><strong>原文定位：</strong>{{ f.evidence }}</div>
            <div class="finding-row"><strong>制度依据：</strong>{{ f.policy_ref }}</div>
            <div class="finding-row sug"><strong>修订建议：</strong>{{ f.suggestion }}</div>
          </article>
        </div>

        <div v-if="(currentReview.matchedCitations || []).length" class="ref-section">
          <h4 class="sec-title">本次审查关联的企业授权制度条文</h4>
          <div class="ref-chips num">
            <span v-for="c in currentReview.matchedCitations" :key="c.chunk_id" class="ref-chip">
              《{{ c.doc_title }}》{{ c.article_no }} · {{ (c.score * 100).toFixed(0) }}%
            </span>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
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

function sevLabel(lv: string) {
  return lv === 'HIGH' ? '高风险' : lv === 'MEDIUM' ? '中风险' : '低风险'
}

function riskLabelCn(lv: string) {
  return lv === 'HIGH' ? '建议驳回修订' : lv === 'MEDIUM' ? '需重点复核' : '整体合规'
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
  grid-template-columns: 432px 1fr;
  gap: 16px;
  align-items: start;
}

.left-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.form-card,
.history-card,
.report-panel {
  padding: 20px 22px;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
  gap: 8px;
}

.card-head h3,
.card-head h4 {
  margin: 0;
  font-size: 15.5px;
  font-weight: 800;
}

.engine-pill {
  font-size: 11px;
  font-weight: 700;
  color: var(--lavender);
  background: var(--lavender-tint);
  border: 1px solid var(--lavender-border);
  padding: 3px 10px;
  border-radius: var(--radius-pill);
}

.sample-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin-bottom: 14px;
  padding: 10px 12px;
  background: var(--bg-warm);
  border-radius: 16px;
  border: 1.5px dashed var(--border-caramel);
}

.sample-label {
  font-size: 12px;
  font-weight: 700;
  color: var(--ink-muted);
}

.inline-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.file-input {
  font-size: 12.5px;
  color: var(--ink-secondary);
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
  max-height: 260px;
  overflow-y: auto;
}

.history-item {
  border: 1.5px solid var(--border-caramel);
  border-radius: 14px;
  padding: 10px 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  background: var(--bg-warm);
  cursor: pointer;
  transition: transform 180ms var(--ease-spring), border-color 160ms ease, background-color 160ms ease;
}

.history-item:hover {
  transform: translateX(3px);
  border-color: var(--coral-border);
}

.history-item.active {
  background: var(--coral-tint);
  border-color: var(--coral-border);
}

.hist-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ink-primary);
}

.hist-sub {
  font-size: 11.5px;
  color: var(--ink-muted);
  margin-top: 3px;
}

.empty-mini {
  text-align: center;
  padding: 20px;
  color: var(--ink-muted);
  font-size: 12.5px;
}

.report-empty {
  padding: 46px 28px;
  text-align: center;
  color: var(--ink-secondary);
}

.report-empty h3 {
  font-size: 20px;
  font-weight: 800;
  margin: 14px 0 8px;
}

.step-preview {
  margin: 16px auto 0;
  max-width: 560px;
  text-align: left;
  background: var(--bg-warm);
  border: 1.5px solid var(--border-caramel);
  border-radius: 18px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13px;
  line-height: 1.65;
}

.sp-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.sp-num {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--butter);
  color: var(--butter-ink);
  font-size: 12px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.report-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 14px;
  margin-bottom: 16px;
}

.report-top h2 {
  font-size: 20px;
  font-weight: 800;
  margin: 0 0 6px;
}

.report-meta {
  font-size: 12.5px;
  color: var(--ink-muted);
}

.verdict-band {
  display: grid;
  grid-template-columns: 184px 1fr;
  gap: 14px;
  padding: 14px;
  border: 1.5px solid var(--border-caramel);
  border-radius: 20px;
  background: var(--bg-warm);
  margin-bottom: 18px;
}

.score-pill-box {
  border-radius: 16px;
  padding: 18px 14px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
  border: 1.5px solid;
}

.score-tone-HIGH { background: var(--rose-tint); border-color: var(--rose-border); color: var(--rose); }
.score-tone-MEDIUM { background: var(--butter-tint); border-color: var(--butter-border); color: var(--butter-ink); }
.score-tone-LOW { background: var(--mint-tint); border-color: var(--mint-border); color: var(--mint); }

.score-num {
  font-size: 32px;
  font-weight: 800;
  line-height: 1;
}

.score-max {
  font-size: 13px;
  font-weight: 600;
  opacity: 0.72;
  margin-left: 2px;
}

.score-lbl {
  font-size: 12px;
  font-weight: 700;
  margin-top: 8px;
}

.verdict-summary {
  padding: 4px 4px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.risk-counts {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.sev-pill {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 700;
  padding: 2px 10px;
  border-radius: var(--radius-pill);
  border: 1.5px solid transparent;
}

.pill-HIGH { background: var(--rose-tint); color: var(--rose); border-color: var(--rose-border); }
.pill-MEDIUM { background: var(--butter-tint); color: var(--butter-ink); border-color: var(--butter-border); }
.pill-LOW { background: var(--mint-tint); color: var(--mint); border-color: var(--mint-border); }

.src-pill {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 10px;
  border-radius: var(--radius-pill);
}

.src-rule { background: var(--coral); color: #ffffff; }
.src-ai { background: var(--lavender-tint); color: var(--lavender); border: 1px solid var(--lavender-border); }

.summary-text {
  margin: 0;
  font-size: 13.5px;
  color: var(--ink-primary);
  line-height: 1.7;
}

.sec-title {
  margin: 16px 0 10px;
  font-size: 14.5px;
  font-weight: 800;
}

.finding-list {
  display: flex;
  flex-direction: column;
  gap: 11px;
}

.finding-card {
  border: 1.5px solid var(--border-caramel);
  border-radius: 18px;
  padding: 14px 16px;
  background: var(--bg-surface);
  transition: transform 200ms var(--ease-spring), box-shadow 200ms ease;
}

.finding-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 18px -6px rgba(173, 120, 72, 0.14);
}

.finding-HIGH { border-color: var(--rose-border); background: var(--bg-finding-high); }
.finding-MEDIUM { border-color: var(--butter-border); background: var(--bg-finding-medium); }
.finding-LOW { border-color: var(--mint-border); background: var(--bg-finding-low); }

.finding-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}

.finding-cat {
  font-size: 12px;
  color: var(--ink-secondary);
  font-weight: 700;
}

.finding-id {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--ink-muted);
}

.finding-title {
  font-size: 14.5px;
  font-weight: 800;
  color: var(--ink-primary);
  margin-bottom: 6px;
}

.finding-row {
  font-size: 13px;
  line-height: 1.68;
  color: var(--ink-secondary);
  margin-top: 4px;
}

.finding-row.sug {
  color: var(--coral-hover);
  font-weight: 500;
}

.ref-section {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1.5px dashed var(--border-caramel);
}

.ref-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ref-chip {
  font-size: 12px;
  font-weight: 600;
  color: var(--mint);
  background: var(--mint-tint);
  border: 1px solid var(--mint-border);
  padding: 4px 12px;
  border-radius: var(--radius-pill);
}

@media (max-width: 1180px) {
  .review-grid,
  .verdict-band {
    grid-template-columns: 1fr;
  }
}
</style>
