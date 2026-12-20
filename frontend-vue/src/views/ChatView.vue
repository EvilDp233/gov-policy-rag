<template>
  <div class="chat-workspace">
    <!-- 左栏：历史合规会话列表（暖石沉槽，弱化辅助区噪声） -->
    <aside class="gov-card session-sidebar">
      <div class="session-head">
        <span class="session-head-title">合规会话</span>
        <el-button type="primary" size="small" plain @click="startNewSession">新会话</el-button>
      </div>
      <div class="session-list">
        <div v-if="sessions.length === 0" class="session-empty">暂无历史会话</div>
        <div
          v-for="s in sessions"
          :key="s.id"
          class="session-item"
          :class="{ active: s.id === currentSessionId }"
          @click="selectSession(s.id)"
        >
          <div class="session-item-title" :title="s.title">{{ s.title }}</div>
          <el-icon class="session-del" @click.stop="removeSession(s.id)"><Delete /></el-icon>
        </div>
      </div>
    </aside>

    <!-- 中栏：主问答对话台 -->
    <section class="gov-card chat-panel">
      <div class="chat-toolbar">
        <div class="toolbar-group">
          <span class="toolbar-label">检索</span>
          <el-radio-group v-model="strategy" size="small">
            <el-radio-button value="hybrid_rerank">混合重排</el-radio-button>
            <el-radio-button value="bm25_only">BM25</el-radio-button>
            <el-radio-button value="vector_only">纯向量</el-radio-button>
          </el-radio-group>
        </div>
        <div class="toolbar-group">
          <span class="toolbar-label">思考额度</span>
          <el-radio-group v-model="thinkingLevel" size="small">
            <el-radio-button value="off" title="关闭思考，max_tokens=900，极速省流 (1x)">关闭</el-radio-button>
            <el-radio-button value="low" title="低思考推理，max_tokens=1400，轻量消耗 (~1.5x)">低</el-radio-button>
            <el-radio-button value="medium" title="中思考均衡推理，max_tokens=2600，推荐 (~2.5x)">中</el-radio-button>
            <el-radio-button value="high" title="高思考多条款深度交叉核验，max_tokens=4096，高消耗 (~4x)">高</el-radio-button>
          </el-radio-group>
        </div>
        <div class="toolbar-group">
          <span class="toolbar-label">模式</span>
          <el-radio-group v-model="qaMode" size="small">
            <el-radio-button value="strict">严格合规</el-radio-button>
            <el-radio-button value="general">制度+通用</el-radio-button>
          </el-radio-group>
        </div>
      </div>

      <div class="quick-prompts">
        <span class="prompt-label">场景演示</span>
        <button
          v-for="p in samplePrompts"
          :key="p.label"
          type="button"
          class="prompt-chip"
          :class="`chip-${p.tone}`"
          @click="sendQuick(p.question)"
        >
          {{ p.label }}
        </button>
      </div>

      <div ref="scrollRef" class="messages-area">
        <div v-if="messages.length === 0" class="empty-guide">
          <BrandSeal :size="48" variant="light" />
          <h3>政企制度合规智能问答</h3>
          <div class="red-header-rule" style="width: 120px; margin: 10px auto 14px"></div>
          <p>
            当前身份：<strong>{{ auth.user?.displayName }}</strong>（{{ auth.user?.departmentLabel }} · {{ auth.user?.clearanceLabel }}）<br />
            试试问 <strong>“你好，我能查哪些制度”</strong>，或体验多轮追问（如问完深圳住宿标准后直接追问 <strong>“那部门经理呢？”</strong>）。
          </p>
        </div>

        <div v-for="(msg, idx) in messages" :key="msg.id || idx" class="msg-block" :class="msg.role">
          <div class="msg-bubble">
            <div class="msg-meta">
              <span class="msg-sender">{{ msg.role === 'user' ? auth.user?.displayName : 'GovPolicyRAG 合规助手' }}</span>
              <span v-if="msg.meta" class="msg-tags num">
                <span v-if="msg.meta.intent === 'general_chat'" class="state-chip chip-ochre">通用协作回复（非制度依据）</span>
                <span v-else-if="msg.meta.intent && msg.meta.intent !== 'policy_qa'" class="state-chip chip-indigo">智能引导</span>

                <span v-if="msg.meta.desensitized" class="state-chip chip-ochre-solid">
                  已脱敏: {{ (msg.meta.desensitizeTypes || []).join(', ') }}
                </span>

                <span v-if="msg.meta.refused" class="state-chip chip-cinnabar-solid">
                  合规拒答 / 越权拦截
                </span>
                <span v-else-if="msg.meta.citations?.length" class="state-chip chip-jade">
                  溯源 {{ msg.meta.citations.length }} 条 · 置信度 {{ ((msg.meta.maxConfidence || 0) * 100).toFixed(0) }}%
                </span>

                <span v-if="msg.meta.cacheHit" class="state-chip chip-jade-solid">
                  <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>
                  权限隔离缓存命中 (0 tok<span v-if="msg.meta.usage?.savedTokens"> · 省 {{ msg.meta.usage.savedTokens }}</span>)
                </span>

                <span v-if="msg.meta.slowQuery" class="state-chip chip-cinnabar">慢查询 ≥3.5s</span>

                <span v-if="!msg.meta.cacheHit && msg.meta.usage && msg.meta.usage.totalTokens > 0" class="state-chip chip-neutral mono">
                  思考:{{ thinkLabel(msg.meta.thinkingLevel) }} · {{ msg.meta.usage.totalTokens }} tok<span v-if="msg.meta.usage.reasoningTokens > 0">(思{{ msg.meta.usage.reasoningTokens }})</span> · ¥{{ Number(msg.meta.usage.estimatedCostCny || 0).toFixed(4) }}
                </span>

                <span class="meta-text mono">{{ msg.meta.latencyMs }}ms · {{ msg.meta.llmProvider }} · {{ msg.meta.traceId }}</span>
              </span>
            </div>

            <!-- 全链路审稽处理流水线 -->
            <div v-if="msg.role === 'assistant' && msg.meta?.pipelineSteps?.length" class="pipeline-bar">
              <div
                v-for="(st, sIdx) in msg.meta.pipelineSteps"
                :key="sIdx"
                class="pipe-step"
                :class="`pipe-${st.status}`"
                :title="st.detail"
              >
                <span class="pipe-dot"></span>
                <span class="pipe-name">{{ st.step }}</span>
                <span class="pipe-detail">{{ st.detail }}</span>
              </div>
            </div>

            <div v-if="msg.meta?.rewrittenQuery" class="inline-notice notice-indigo">
              多轮上下文消解：已重构检索问句 → <code>{{ msg.meta.rewrittenQuery }}</code>
            </div>

            <div v-if="msg.meta?.desensitized" class="inline-notice notice-ochre">
              PII 脱敏网关拦截：敏感明文已掩码后再送检 → <code>{{ msg.meta.questionMasked }}</code>
            </div>

            <details v-if="msg.meta?.reasoningContent || msg.streaming" class="reasoning-box" :open="msg.streaming && !msg.content">
              <summary class="reasoning-summary">
                <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M12 2v4M12 18v4M4.93 4.93l2.83 2.83M16.24 16.24l2.83 2.83M2 12h4M18 12h4M4.93 19.07l2.83-2.83M16.24 7.76l2.83-2.83"/></svg>
                <span v-if="msg.streaming && !msg.content">正在深度推理中（思考档位：{{ thinkLabel(msg.meta?.thinkingLevel) }}）...</span>
                <span v-else-if="msg.meta?.reasoningContent">深度思考推理轨迹（档位：{{ thinkLabel(msg.meta?.thinkingLevel) }} · 思考消耗 <span class="num">{{ msg.meta?.usage?.reasoningTokens ?? '流式' }}</span> tokens，点击展开/收起）</span>
                <span v-else>正在检索授权制度并生成合规解答...</span>
              </summary>
              <div v-if="msg.meta?.reasoningContent" class="reasoning-text">{{ msg.meta.reasoningContent }}</div>
            </details>

            <div class="msg-text" v-html="msg.role === 'assistant' ? renderMarkdown(msg.content) : escapeUser(msg.content)"></div>
            <span v-if="msg.streaming" class="stream-cursor"></span>

            <!-- 原文依据快速定位 -->
            <div v-if="msg.meta?.citations?.length" class="msg-citations-bar">
              <span class="cite-hint">原文依据</span>
              <button
                v-for="(c, cIdx) in msg.meta.citations"
                :key="c.chunkId"
                type="button"
                class="cite-jump-btn num"
                @click="selectCitations(msg.meta!.citations, cIdx)"
              >
                [{{ cIdx + 1 }}] 《{{ shortTitle(c.docTitle) }}》{{ c.articleNo }} · {{ (c.score * 100).toFixed(0) }}%
              </button>
            </div>

            <!-- 回答质量反馈闭环（统一描边 SVG 图标，零 Emoji） -->
            <div v-if="msg.role === 'assistant' && msg.id" class="feedback-bar">
              <span class="fb-label">质量复核</span>
              <button
                type="button"
                class="fb-btn"
                :class="{ 'fb-up-active': msg.feedback === 'UP' }"
                @click="submitThumb(msg, 'UP')"
              >
                <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M7 10v12"/><path d="M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2.76a2 2 0 0 0 1.79-1.11L12 2a3.13 3.13 0 0 1 3 3.88Z"/></svg>
                准确有依据
              </button>
              <button
                type="button"
                class="fb-btn"
                :class="{ 'fb-down-active': msg.feedback === 'DOWN' }"
                @click="openDownDialog(msg)"
              >
                <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M17 14V2"/><path d="M9 18.12 10 14H4.17a2 2 0 0 1-1.92-2.56l2.33-8A2 2 0 0 1 6.5 2H20a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.76a2 2 0 0 0-1.79 1.11L12 22a3.13 3.13 0 0 1-3-3.88Z"/></svg>
                有误 / 需优化
              </button>
              <span v-if="msg.feedbackNote" class="fb-note">备注：{{ msg.feedbackNote }}</span>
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
          placeholder="输入制度合规问题、多轮追问（如“那部门经理呢？”）或含手机号/工号测试脱敏，Enter 发送..."
          @keydown.enter.exact.prevent="handleSend"
        />
        <el-button v-if="!sending" type="primary" class="send-btn" @click="handleSend">
          发送提问
        </el-button>
        <el-button v-else type="danger" plain class="send-btn" @click="stopStreaming">
          停止生成
        </el-button>
      </div>
    </section>

    <!-- 右栏：原文条款溯源检视面板 -->
    <aside class="gov-card citation-panel">
      <div class="citation-header">
        <h3>原文条款溯源</h3>
        <span class="cit-count mono num">{{ activeCitations.length }} 条</span>
      </div>
      <div v-if="activeCitations.length === 0" class="citation-empty">
        发起制度合规提问后，此处实时展示命中的原文条款、密级印鉴与置信度；点击卡片即可打开<strong>红头制度全文阅读器并定位该条</strong>。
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
            <span class="cit-index mono">#{{ i + 1 }}</span>
            <span class="cit-sec" :class="`security-badge-${c.securityLevel}`">
              {{ secLabel(c.securityLevel) }}
            </span>
            <span class="cit-score mono num">置信度 {{ (c.score * 100).toFixed(1) }}%</span>
          </div>
          <div class="cit-title">《{{ c.docTitle }}》</div>
          <div class="cit-loc">
            <span class="mono">{{ c.docCode }}</span> · {{ c.chapter }} · <strong>{{ c.articleNo }}</strong>
          </div>
          <div class="cit-snippet">{{ c.snippet }}</div>
          <div class="cit-actions">
            <el-button link type="primary" size="small" @click.stop="openFullDoc(c.docId, c.articleNo)">
              查阅红头全文并定位 {{ c.articleNo }} →
            </el-button>
          </div>
        </div>
      </div>
    </aside>

    <!-- 红头制度全文高亮阅读器抽屉 -->
    <el-drawer v-model="readerVisible" title="授权制度原文阅览" size="52%">
      <div v-if="readerLoading" style="padding: 24px; color: var(--ink-muted)">正在加载经权限校验的制度原文...</div>
      <div v-else-if="readerDoc" class="reader-sheet">
        <div class="reader-doc-header">
          <div class="reader-doc-code mono">{{ readerDoc.docCode }}</div>
          <h2 class="reader-doc-title">{{ readerDoc.title }}</h2>
          <div class="red-header-rule" style="margin: 14px 0 12px"></div>
          <div class="reader-meta">
            <span class="cit-sec" :class="`security-badge-${readerDoc.securityLevel}`">{{ readerDoc.securityLabel }}</span>
            <span class="reader-meta-pill">{{ readerDoc.departmentLabel }}</span>
            <span class="reader-date mono">生效日期：{{ readerDoc.effectiveDate || '-' }}</span>
          </div>
        </div>
        <div class="reader-content" v-html="highlightedFullText"></div>
      </div>
    </el-drawer>

    <!-- 纠错反馈弹窗 -->
    <el-dialog v-model="fbDialogVisible" title="提交回答纠错反馈（同步沉淀至审计台账）" width="460px">
      <el-input
        v-model="fbNoteInput"
        type="textarea"
        :rows="3"
        placeholder="请说明问题原因（例如：条款引用不够精准 / 希望补充细则说明 / 误拒答）"
      />
      <template #footer>
        <el-button @click="fbDialogVisible = false">取消</el-button>
        <el-button type="danger" @click="confirmDownFeedback">提交反馈</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
import { useAuthStore } from '@/stores/auth'
import { docApi, qaApi, sessionApi, type CitationItem, type QaAskResponse } from '@/api/client'
import { renderMarkdown } from '@/utils/markdown'

interface ChatMessage {
  id?: number
  role: 'user' | 'assistant'
  content: string
  streaming?: boolean
  meta?: Partial<QaAskResponse> & { citations: CitationItem[]; pipelineSteps?: any[] }
  feedback?: 'UP' | 'DOWN' | null
  feedbackNote?: string | null
}

const route = useRoute()
const auth = useAuthStore()

const sessions = ref<any[]>([])
const currentSessionId = ref<number | null>(null)
const strategy = ref<'hybrid_rerank' | 'bm25_only' | 'vector_only'>('hybrid_rerank')
const qaMode = ref<'strict' | 'general'>('strict')
const thinkingLevel = ref<'off' | 'low' | 'medium' | 'high'>('medium')
const question = ref('')
const sending = ref(false)
const messages = ref<ChatMessage[]>([])
const activeCitations = ref<CitationItem[]>([])
const highlightedIdx = ref(0)
const scrollRef = ref<HTMLElement | null>(null)
let streamAbortController: AbortController | null = null

function stopStreaming() {
  if (streamAbortController) {
    streamAbortController.abort()
    streamAbortController = null
  }
}

const readerVisible = ref(false)
const readerLoading = ref(false)
const readerDoc = ref<any>(null)
const readerHighlightArticle = ref('')

const fbDialogVisible = ref(false)
const fbNoteInput = ref('')
const fbTargetMsg = ref<ChatMessage | null>(null)

const samplePrompts = [
  { label: '权限范围引导', tone: 'neutral', question: '你好，我当前可以查哪些制度？' },
  { label: '差旅住宿标准', tone: 'jade', question: '普通员工出差去深圳，住宿费报销限额每天最高多少钱？' },
  { label: '多轮追问演示', tone: 'indigo', question: '那部门经理呢？' },
  { label: 'PII 脱敏测试', tone: 'ochre', question: '我工号EMP20260088，手机号13812345678，请问晚上加班到几点可以报销打车费？' },
  { label: '机密越权拦截', tone: 'cinnabar', question: '单笔500万元以上的大额资金支付需要提交党委会和董事会审批吗？' },
  { label: '库外防幻觉拒答', tone: 'neutral', question: '请推荐三只明年涨幅最高的新能源科技股票。' }
]

const highlightedFullText = computed(() => {
  const txt = readerDoc.value?.contentText || ''
  const escaped = txt.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  const lines = escaped.split('\n')
  const art = readerHighlightArticle.value
  return lines
    .map((line: string) => {
      if (art && line.includes(art)) {
        return `<div class="reader-line reader-hl" id="hl-article">${line}</div>`
      }
      if (line.startsWith('#')) {
        return `<div class="reader-heading">${line.replace(/^#+\s*/, '')}</div>`
      }
      return `<div class="reader-line">${line || '&nbsp;'}</div>`
    })
    .join('')
})

function escapeUser(t: string) {
  return t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br/>')
}

function secLabel(level: number) {
  return level === 3 ? '机密' : level === 2 ? '内部' : '公开'
}

function thinkLabel(lv?: string) {
  return lv === 'off' ? '关闭' : lv === 'low' ? '低' : lv === 'high' ? '高' : '中'
}

function shortTitle(title: string) {
  return title.length > 14 ? title.slice(0, 14) + '…' : title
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

async function loadSessions() {
  sessions.value = await sessionApi.list()
}

async function selectSession(id: number) {
  currentSessionId.value = id
  const rows = await sessionApi.messages(id)
  messages.value = rows.map((r: any) => ({
    id: r.id,
    role: r.role,
    content: r.content,
    meta: r.meta || undefined,
    feedback: r.feedback,
    feedbackNote: r.feedbackNote
  }))
  const lastAssistant = [...messages.value].reverse().find((m) => m.role === 'assistant' && m.meta?.citations?.length)
  activeCitations.value = lastAssistant?.meta?.citations || []
  highlightedIdx.value = 0
  await scrollToBottom()
}

function startNewSession() {
  currentSessionId.value = null
  messages.value = []
  activeCitations.value = []
}

async function removeSession(id: number) {
  await sessionApi.remove(id)
  if (currentSessionId.value === id) {
    startNewSession()
  }
  await loadSessions()
  ElMessage.success('会话已删除')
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

  const assistantMsg: ChatMessage = {
    role: 'assistant',
    content: '',
    streaming: true,
    meta: {
      thinkingLevel: thinkingLevel.value,
      reasoningContent: '',
      citations: [],
      pipelineSteps: []
    },
    feedback: null,
    feedbackNote: null
  }
  messages.value.push(assistantMsg)
  const reactiveAssistant = messages.value[messages.value.length - 1]
  await scrollToBottom()

  sending.value = true
  streamAbortController = new AbortController()
  try {
    await qaApi.askStream(
      {
        question: q,
        strategy: strategy.value,
        qaMode: qaMode.value,
        thinkingLevel: thinkingLevel.value,
        topK: 5,
        sessionId: currentSessionId.value
      },
      {
        onGateway: (ev) => {
          currentSessionId.value = ev.sessionId
          reactiveAssistant.meta = {
            ...(reactiveAssistant.meta || { citations: [] }),
            sessionId: ev.sessionId,
            traceId: ev.traceId,
            desensitized: ev.desensitized,
            desensitizeTypes: ev.desensitizeTypes,
            questionMasked: ev.questionMasked,
            pipelineSteps: ev.pipelineSteps || []
          }
        },
        onMeta: (ev) => {
          reactiveAssistant.meta = {
            ...(reactiveAssistant.meta || { citations: [] }),
            intent: ev.intent,
            rewrittenQuery: ev.rewrittenQuery,
            thinkingLevel: ev.thinkingLevel,
            retrievalStrategy: ev.retrievalStrategy,
            authorizedPoolSize: ev.authorizedPoolSize,
            maxConfidence: ev.maxConfidence,
            cacheHit: ev.cacheHit,
            citations: ev.citations || [],
            pipelineSteps: ev.pipelineSteps || reactiveAssistant.meta?.pipelineSteps || []
          }
          if (ev.citations?.length) {
            activeCitations.value = ev.citations
            highlightedIdx.value = 0
          }
          scrollToBottom()
        },
        onReasoningDelta: (delta) => {
          if (reactiveAssistant.meta) {
            reactiveAssistant.meta.reasoningContent = (reactiveAssistant.meta.reasoningContent || '') + delta
          }
          scrollToBottom()
        },
        onContentDelta: (delta) => {
          reactiveAssistant.content += delta
          scrollToBottom()
        },
        onDone: (finalData) => {
          currentSessionId.value = finalData.sessionId
          reactiveAssistant.id = finalData.messageId
          reactiveAssistant.content = finalData.answer
          reactiveAssistant.meta = finalData
          reactiveAssistant.streaming = false
          activeCitations.value = finalData.citations || []
          highlightedIdx.value = 0
          loadSessions()
          scrollToBottom()
        },
        onError: (msg) => {
          ElMessage.error(msg)
          reactiveAssistant.streaming = false
        }
      },
      streamAbortController.signal
    )
  } catch (err: any) {
    if (err?.name === 'AbortError') {
      reactiveAssistant.content += reactiveAssistant.content ? '\n\n*（已手动停止生成）*' : '*（已手动停止生成）*'
    } else {
      ElMessage.error(err?.message || '流式生成中断')
    }
  } finally {
    reactiveAssistant.streaming = false
    sending.value = false
    streamAbortController = null
    await scrollToBottom()
  }
}

async function submitThumb(msg: ChatMessage, fb: 'UP' | 'DOWN') {
  if (!msg.id) return
  await qaApi.feedback(msg.id, fb, fb === 'UP' ? '用户确认准确' : '')
  msg.feedback = fb
  msg.feedbackNote = fb === 'UP' ? '用户确认准确' : msg.feedbackNote
  ElMessage.success('已记录正向反馈并同步至审计日志')
}

function openDownDialog(msg: ChatMessage) {
  fbTargetMsg.value = msg
  fbNoteInput.value = msg.feedbackNote || ''
  fbDialogVisible.value = true
}

async function confirmDownFeedback() {
  if (!fbTargetMsg.value?.id) return
  await qaApi.feedback(fbTargetMsg.value.id, 'DOWN', fbNoteInput.value.trim() || '回答需优化')
  fbTargetMsg.value.feedback = 'DOWN'
  fbTargetMsg.value.feedbackNote = fbNoteInput.value.trim() || '回答需优化'
  fbDialogVisible.value = false
  ElMessage.success('纠错反馈已沉淀至审计日志，用于后续检索优化')
}

async function openFullDoc(docId: number, articleNo: string) {
  readerVisible.value = true
  readerLoading.value = true
  readerHighlightArticle.value = articleNo
  try {
    readerDoc.value = await docApi.detail(docId)
    await nextTick()
    const el = document.getElementById('hl-article')
    if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' })
  } finally {
    readerLoading.value = false
  }
}

onMounted(async () => {
  await loadSessions()
  const qSid = route.query.sessionId ? Number(route.query.sessionId) : null
  if (qSid) {
    await selectSession(qSid)
  } else if (sessions.value.length > 0) {
    await selectSession(sessions.value[0].id)
  }
})
</script>

<style scoped>
.chat-workspace {
  display: grid;
  grid-template-columns: 214px 1fr 336px;
  gap: 14px;
  height: calc(100vh - 96px);
}

.session-sidebar {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--bg-subtle);
}

.session-head {
  padding: 12px 12px;
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: var(--bg-surface);
}

.session-head-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-primary);
}

.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-empty {
  text-align: center;
  color: var(--ink-muted);
  font-size: 12.5px;
  padding: 28px 8px;
}

.session-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  font-size: 12.5px;
  color: var(--ink-secondary);
  border: 1px solid transparent;
  transition: background-color 140ms var(--ease-operate), border-color 140ms var(--ease-operate);
}

.session-item:hover {
  background: var(--bg-recessed);
  color: var(--ink-primary);
}

.session-item.active {
  background: var(--bg-surface);
  border-color: var(--indigo-border);
  color: var(--indigo);
  font-weight: 600;
}

.session-item-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-del {
  color: var(--ink-muted);
  flex-shrink: 0;
  opacity: 0.65;
}

.session-del:hover {
  color: var(--cinnabar);
  opacity: 1;
}

.chat-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-toolbar {
  padding: 10px 14px;
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  background: var(--bg-surface);
}

.toolbar-group {
  display: flex;
  align-items: center;
  gap: 7px;
}

.toolbar-label {
  font-size: 12.5px;
  color: var(--ink-muted);
  font-weight: 500;
}

.quick-prompts {
  padding: 8px 14px;
  background: var(--bg-subtle);
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.prompt-label {
  font-size: 12px;
  color: var(--ink-muted);
  margin-right: 2px;
}

.prompt-chip {
  font-family: inherit;
  font-size: 12px;
  padding: 3px 9px;
  border-radius: var(--radius-xs);
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface);
  color: var(--ink-secondary);
  cursor: pointer;
  transition: border-color 140ms var(--ease-operate), background-color 140ms var(--ease-operate), color 140ms var(--ease-operate);
}

.prompt-chip:hover {
  border-color: var(--indigo);
  color: var(--indigo);
  background: var(--indigo-tint);
}

.chip-jade { border-color: var(--jade-border); color: var(--jade); background: var(--jade-tint); }
.chip-indigo { border-color: var(--indigo-border); color: var(--indigo); background: var(--indigo-tint); }
.chip-ochre { border-color: var(--ochre-border); color: var(--ochre); background: var(--ochre-tint); }
.chip-cinnabar { border-color: var(--cinnabar-border); color: var(--cinnabar); background: var(--cinnabar-tint); }

.messages-area {
  flex: 1;
  overflow-y: auto;
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.empty-guide {
  margin: auto;
  text-align: center;
  max-width: 480px;
  color: var(--ink-secondary);
  line-height: 1.75;
}

.empty-guide h3 {
  font-family: var(--font-serif);
  font-size: 20px;
  margin: 12px 0 0;
  color: var(--ink-primary);
}

.msg-block {
  display: flex;
}

.msg-block.user {
  justify-content: flex-end;
}

.msg-bubble {
  max-width: 92%;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  font-size: 13.8px;
}

.msg-block.user .msg-bubble {
  background: var(--indigo);
  color: #ffffff;
}

.msg-block.assistant .msg-bubble {
  width: 100%;
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  color: var(--ink-primary);
}

.msg-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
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

.state-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11.5px;
  font-weight: 500;
  padding: 1px 7px;
  border-radius: var(--radius-xs);
  border: 1px solid transparent;
}

.chip-neutral { background: var(--bg-recessed); border-color: var(--border-hairline); color: var(--ink-secondary); }
.chip-jade-solid { background: var(--jade); color: #ffffff; }
.chip-ochre-solid { background: var(--ochre); color: #ffffff; }
.chip-cinnabar-solid { background: var(--cinnabar); color: #ffffff; }

.meta-text {
  color: var(--ink-muted);
  font-size: 11px;
}

.pipeline-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
  padding: 8px 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-sm);
}

.pipe-step {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  padding: 2px 8px;
  border-radius: var(--radius-xs);
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
}

.pipe-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.pipe-ok .pipe-dot { background: var(--jade); }
.pipe-warn .pipe-dot { background: var(--ochre); }
.pipe-blocked .pipe-dot { background: var(--cinnabar); }

.pipe-name {
  font-weight: 600;
  color: var(--ink-primary);
}

.pipe-detail {
  color: var(--ink-muted);
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.inline-notice {
  border-radius: var(--radius-sm);
  padding: 7px 11px;
  font-size: 12px;
  margin-bottom: 8px;
  border: 1px solid;
}

.notice-indigo {
  background: var(--indigo-tint);
  border-color: var(--indigo-border);
  color: var(--indigo);
}

.notice-ochre {
  background: var(--ochre-tint);
  border-color: var(--ochre-border);
  color: var(--ochre);
}

.reasoning-box {
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-sm);
  padding: 8px 12px;
  margin-bottom: 10px;
}

.reasoning-summary {
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-secondary);
  display: flex;
  align-items: center;
  gap: 6px;
  list-style: none;
}

.reasoning-summary::-webkit-details-marker {
  display: none;
}

.reasoning-text {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--border-hairline);
  font-size: 12.5px;
  line-height: 1.68;
  color: var(--ink-secondary);
  white-space: pre-wrap;
  max-height: 220px;
  overflow-y: auto;
}

.stream-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  background: var(--indigo);
  margin-left: 3px;
  vertical-align: -2px;
  animation: blink-cur 0.9s steps(2) infinite;
}

@keyframes blink-cur {
  50% { opacity: 0; }
}

.msg-citations-bar {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--border-hairline);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.cite-hint {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-muted);
  margin-right: 2px;
}

.cite-jump-btn {
  font-family: inherit;
  font-size: 12px;
  padding: 3px 9px;
  border-radius: var(--radius-xs);
  border: 1px solid var(--indigo-border);
  background: var(--indigo-tint);
  color: var(--indigo);
  cursor: pointer;
  transition: background-color 140ms var(--ease-operate);
}

.cite-jump-btn:hover {
  background: #dde6f2;
}

.feedback-bar {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--border-hairline);
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.fb-label {
  font-size: 12px;
  color: var(--ink-muted);
}

.fb-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: inherit;
  font-size: 12px;
  padding: 3px 10px;
  border-radius: var(--radius-xs);
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface);
  color: var(--ink-secondary);
  cursor: pointer;
  transition: all 140ms var(--ease-operate);
}

.fb-btn:hover {
  border-color: var(--border-strong);
  color: var(--ink-primary);
}

.fb-up-active {
  background: var(--jade-tint);
  border-color: var(--jade-border);
  color: var(--jade);
  font-weight: 600;
}

.fb-down-active {
  background: var(--cinnabar-tint);
  border-color: var(--cinnabar-border);
  color: var(--cinnabar);
  font-weight: 600;
}

.fb-note {
  font-size: 12px;
  color: var(--ink-muted);
}

.input-bar {
  padding: 12px 14px;
  border-top: 1px solid var(--border-hairline);
  background: var(--bg-subtle);
  display: flex;
  gap: 10px;
  align-items: stretch;
}

.send-btn {
  min-width: 96px;
  height: auto;
}

/* Right Citation Inspector */
.citation-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.citation-header {
  padding: 12px 15px;
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.citation-header h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-primary);
}

.cit-count {
  font-size: 11.5px;
  color: var(--ink-muted);
  background: var(--bg-recessed);
  padding: 1px 7px;
  border-radius: var(--radius-xs);
}

.citation-empty {
  padding: 36px 20px;
  font-size: 13px;
  color: var(--ink-muted);
  line-height: 1.75;
}

.citation-list {
  flex: 1;
  overflow-y: auto;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.citation-card {
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-sm);
  padding: 11px 12px;
  background: var(--bg-subtle);
  cursor: pointer;
  transition: border-color 140ms var(--ease-operate), background-color 140ms var(--ease-operate);
}

.citation-card:hover {
  border-color: var(--border-strong);
}

.citation-card.highlighted {
  border-color: var(--indigo);
  background: var(--indigo-tint);
}

.cit-top {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 6px;
}

.cit-index {
  font-weight: 700;
  font-size: 12px;
  color: var(--indigo);
}

.cit-sec {
  font-size: 11px;
  padding: 1px 6px;
}

.cit-score {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--ink-muted);
}

.cit-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
}

.cit-loc {
  font-size: 11.5px;
  color: var(--ink-secondary);
  margin: 4px 0 6px;
}

.cit-snippet {
  font-size: 12.5px;
  color: var(--ink-secondary);
  line-height: 1.65;
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.cit-actions {
  margin-top: 8px;
}

/* Signature Red-Header Policy Reader Sheet */
.reader-sheet {
  padding: 4px 8px 24px;
}

.reader-doc-header {
  text-align: center;
  margin-bottom: 18px;
}

.reader-doc-code {
  font-size: 12px;
  color: var(--cinnabar);
  letter-spacing: 0.06em;
  margin-bottom: 6px;
}

.reader-doc-title {
  font-family: var(--font-serif);
  font-size: 21px;
  font-weight: 700;
  margin: 0;
  color: var(--ink-primary);
}

.reader-meta {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.reader-meta-pill {
  font-size: 12px;
  color: var(--ink-secondary);
  background: var(--bg-recessed);
  padding: 2px 8px;
  border-radius: var(--radius-xs);
}

.reader-date {
  font-size: 12px;
  color: var(--ink-muted);
}

.reader-content {
  font-size: 14px;
  line-height: 1.9;
  color: var(--ink-primary);
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-md);
  padding: 18px 22px;
}

.reader-content :deep(.reader-heading) {
  font-family: var(--font-serif);
  font-size: 15.5px;
  font-weight: 700;
  color: var(--indigo);
  margin: 16px 0 6px;
}

.reader-content :deep(.reader-line) {
  padding: 2px 6px;
  border-radius: var(--radius-xs);
}

.reader-content :deep(.reader-hl) {
  background: #fef3c7;
  border: 1px solid #eab308;
  font-weight: 600;
  padding: 6px 10px;
  margin: 6px 0;
}

@media (max-width: 1220px) {
  .chat-workspace {
    grid-template-columns: 188px 1fr 290px;
  }
}
</style>
