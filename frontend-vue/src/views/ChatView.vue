<template>
  <div class="chat-grid">
    <!-- 左侧主问答区 -->
    <div class="gov-card chat-panel">
      <div class="chat-toolbar">
        <div class="toolbar-left">
          <span class="toolbar-label">检索策略：</span>
          <el-radio-group v-model="strategy" size="small">
            <el-radio-button value="hybrid_rerank">混合检索 + 重排（推荐）</el-radio-button>
            <el-radio-button value="bm25_only">纯 BM25</el-radio-button>
            <el-radio-button value="vector_only">纯向量</el-radio-button>
          </el-radio-group>
        </div>
        <el-button size="small" text @click="messages = []; activeCitations = []">清空对话</el-button>
      </div>

      <!-- 演示快捷测试问题 -->
      <div class="quick-prompts">
        <span class="prompt-label">场景演示快捷提问：</span>
        <el-tag
          v-for="p in samplePrompts"
          :key="p.label"
          :type="p.tagType"
          effect="light"
          class="prompt-chip"
          @click="sendQuick(p.question)"
        >
          {{ p.label }}
        </el-tag>
      </div>

      <div ref="scrollRef" class="messages-area">
        <div v-if="messages.length === 0" class="empty-guide">
          <el-icon :size="40" color="#2563eb"><ChatDotRound /></el-icon>
          <h3>政企制度合规问答助手</h3>
          <p>
            当前身份：<strong>{{ auth.user?.displayName }}</strong>（{{ auth.user?.departmentLabel }} · {{ auth.user?.clearanceLabel }}）。
            <br />
            系统将在检索层强制过滤您权限范围外的制度，并对手机号/身份证/银行卡自动脱敏后留存审计日志。
          </p>
        </div>

        <div v-for="(msg, idx) in messages" :key="idx" class="msg-block" :class="msg.role">
          <div class="msg-bubble">
            <div class="msg-meta">
              <span class="msg-sender">{{ msg.role === 'user' ? auth.user?.displayName : 'GovPolicyRAG 合规助手' }}</span>
              <span v-if="msg.meta" class="msg-tags">
                <el-tag v-if="msg.meta.desensitized" type="warning" size="small" effect="dark">
                  已脱敏: {{ msg.meta.desensitizeTypes.join(', ') }}
                </el-tag>
                <el-tag v-if="msg.meta.refused" type="danger" size="small" effect="dark">
                  合规拒答 / 越权拦截
                </el-tag>
                <el-tag v-else type="success" size="small" effect="plain">
                  命中 {{ msg.meta.citations.length }} 条依据
                </el-tag>
                <span class="meta-text">{{ msg.meta.latencyMs }}ms · {{ msg.meta.llmProvider }} · {{ msg.meta.traceId }}</span>
              </span>
            </div>

            <div v-if="msg.meta?.desensitized" class="mask-alert">
              安全网关已自动掩码敏感信息，送检问题：<code>{{ msg.meta.questionMasked }}</code>
            </div>

            <div class="msg-text" v-html="renderText(msg.content)"></div>

            <div v-if="msg.meta && msg.meta.citations.length > 0" class="msg-citations-bar">
              <span class="cite-hint">点击查看右侧原文溯源：</span>
              <el-button
                v-for="(c, cIdx) in msg.meta.citations"
                :key="c.chunkId"
                size="small"
                plain
                type="primary"
                @click="selectCitations(msg.meta!.citations, cIdx)"
              >
                [{{ cIdx + 1 }}] 《{{ shortTitle(c.docTitle) }}》{{ c.articleNo }} ({{ (c.score * 100).toFixed(0) }}%)
              </el-button>
            </div>
          </div>
        </div>
      </div>

      <div class="input-bar">
        <el-input
          v-model="question"
          type="textarea"
          :rows="2"
          resize="none"
          placeholder="请输入制度合规问题（试试包含手机号/身份证测试脱敏，或切换普通员工账号提问500万资金审批测试越权拦截）..."
          @keydown.enter.exact.prevent="handleSend"
        />
        <el-button type="primary" :loading="sending" class="send-btn" @click="handleSend">
          发送提问
        </el-button>
      </div>
    </div>

    <!-- 右侧原文条款溯源抽屉面板 -->
    <div class="gov-card citation-panel">
      <div class="citation-header">
        <h3>原文条款溯源</h3>
        <el-tag size="small" type="info">{{ activeCitations.length }} 条</el-tag>
      </div>
      <div v-if="activeCitations.length === 0" class="citation-empty">
        发起合规提问后，此处将实时高亮展示命中的制度原文、章节条款编号、安全密级与置信度分值，杜绝大模型幻觉。
      </div>
      <div v-else class="citation-list">
        <div
          v-for="(c, i) in activeCitations"
          :key="c.chunkId"
          class="citation-card"
          :class="{ highlighted: i === highlightedIdx }"
          @click="highlightedIdx = i"
        >
          <div class="cit-top">
            <span class="cit-index">#{{ i + 1 }}</span>
            <el-tag :class="`security-badge-${c.securityLevel}`" size="small" effect="plain">
              {{ secLabel(c.securityLevel) }}
            </el-tag>
            <span class="cit-score">置信度 {{ (c.score * 100).toFixed(1) }}%</span>
          </div>
          <div class="cit-title">《{{ c.docTitle }}》</div>
          <div class="cit-loc">{{ c.docCode }} · {{ c.chapter }} · <strong>{{ c.articleNo }}</strong></div>
          <div class="cit-snippet">{{ c.snippet }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, nextTick } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { qaApi, type CitationItem, type QaAskResponse } from '@/api/client'

interface ChatMessage {
  role: 'user' | 'assistant'
  content: string
  meta?: QaAskResponse
}

const auth = useAuthStore()
const strategy = ref<'hybrid_rerank' | 'bm25_only' | 'vector_only'>('hybrid_rerank')
const question = ref('')
const sending = ref(false)
const messages = ref<ChatMessage[]>([])
const activeCitations = ref<CitationItem[]>([])
const highlightedIdx = ref(0)
const scrollRef = ref<HTMLElement | null>(null)

const samplePrompts = [
  {
    label: '正常公开查询（差旅住宿）',
    tagType: 'success' as const,
    question: '普通员工出差去深圳，住宿费报销限额每天最高多少钱？'
  },
  {
    label: 'PII 脱敏测试（含手机号+工号）',
    tagType: 'warning' as const,
    question: '我工号EMP20260088，手机号13812345678，请问晚上加班到几点可以报销打车费？'
  },
  {
    label: '机密越权测试（500万资金审批）',
    tagType: 'danger' as const,
    question: '单笔500万元以上的大额资金支付需要提交党委会和董事会审批吗？'
  },
  {
    label: '采购内部制度（围标黑名单）',
    tagType: 'primary' as const,
    question: '供应商发生围标串标行为怎么处罚？黑名单禁入几年？'
  },
  {
    label: '防幻觉拒答测试（制度库外问题）',
    tagType: 'info' as const,
    question: '请推荐三只明年涨幅最高的新能源科技股票。'
  }
]

function secLabel(level: number) {
  return level === 3 ? '机密' : level === 2 ? '内部' : '公开'
}

function shortTitle(title: string) {
  return title.length > 14 ? title.slice(0, 14) + '…' : title
}

function renderText(text: string) {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    .replace(/\n/g, '<br/>')
}

function selectCitations(list: CitationItem[], idx: number) {
  activeCitations.value = list
  highlightedIdx.value = idx
}

async function scrollToBottom() {
  await nextTick()
  if (scrollRef.value) {
    scrollRef.value.scrollTop = scrollRef.value.scrollHeight
  }
}

async function sendQuick(q: string) {
  question.value = q
  await handleSend()
}

async function handleSend() {
  const q = question.value.trim()
  if (!q || sending.value) return
  question.value = ''
  messages.value.push({ role: 'user', content: q })
  await scrollToBottom()

  sending.value = true
  try {
    const res = await qaApi.ask(q, strategy.value, 5)
    messages.value.push({
      role: 'assistant',
      content: res.answer,
      meta: res
    })
    activeCitations.value = res.citations || []
    highlightedIdx.value = 0
    await scrollToBottom()
  } finally {
    sending.value = false
  }
}
</script>

<style scoped>
.chat-grid {
  display: grid;
  grid-template-columns: 1fr 370px;
  gap: 18px;
  height: calc(100vh - 104px);
}
.chat-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.chat-toolbar {
  padding: 12px 16px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.toolbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.toolbar-label {
  font-size: 13px;
  color: #475569;
  font-weight: 500;
}
.quick-prompts {
  padding: 10px 16px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.prompt-label {
  font-size: 12px;
  color: #64748b;
}
.prompt-chip {
  cursor: pointer;
}
.messages-area {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.empty-guide {
  margin: auto;
  text-align: center;
  max-width: 520px;
  color: #475569;
  line-height: 1.7;
}
.empty-guide h3 {
  margin: 12px 0 8px;
  color: #0f172a;
}
.msg-block {
  display: flex;
}
.msg-block.user {
  justify-content: flex-end;
}
.msg-bubble {
  max-width: 86%;
  padding: 14px 16px;
  border-radius: 12px;
  line-height: 1.65;
  font-size: 14px;
}
.msg-block.user .msg-bubble {
  background: #1d4ed8;
  color: #ffffff;
}
.msg-block.assistant .msg-bubble {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  color: #1e293b;
}
.msg-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12px;
}
.msg-sender {
  font-weight: 600;
}
.msg-tags {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.meta-text {
  color: #64748b;
  font-size: 11px;
}
.mask-alert {
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #92400e;
  border-radius: 6px;
  padding: 6px 10px;
  font-size: 12px;
  margin-bottom: 8px;
}
.msg-citations-bar {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed #cbd5e1;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.cite-hint {
  font-size: 12px;
  color: #64748b;
}
.input-bar {
  padding: 12px 16px;
  border-top: 1px solid #e2e8f0;
  display: flex;
  gap: 12px;
  align-items: flex-end;
}
.send-btn {
  height: 52px;
  padding: 0 22px;
}
.citation-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.citation-header {
  padding: 14px 16px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.citation-header h3 {
  margin: 0;
  font-size: 15px;
}
.citation-empty {
  padding: 28px 18px;
  color: #64748b;
  font-size: 13px;
  line-height: 1.7;
}
.citation-list {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.citation-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px;
  cursor: pointer;
  background: #fff;
  transition: all 0.15s;
}
.citation-card.highlighted {
  border-color: #2563eb;
  background: #eff6ff;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.12);
}
.cit-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.cit-index {
  font-weight: 700;
  color: #1d4ed8;
  font-size: 13px;
}
.cit-score {
  margin-left: auto;
  font-size: 12px;
  color: #047857;
  font-weight: 600;
}
.cit-title {
  font-weight: 600;
  font-size: 13.5px;
  color: #0f172a;
}
.cit-loc {
  font-size: 12px;
  color: #475569;
  margin: 4px 0 8px;
}
.cit-snippet {
  font-size: 12.5px;
  line-height: 1.65;
  color: #334155;
  background: rgba(255, 255, 255, 0.78);
  padding: 8px;
  border-radius: 6px;
  border-left: 3px solid #2563eb;
}
</style>
