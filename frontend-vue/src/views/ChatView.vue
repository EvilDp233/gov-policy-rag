<template>
  <div class="chat-workspace">
    <!-- 左栏：持久化历史会话列表 -->
    <div class="gov-card session-sidebar">
      <div class="session-head">
        <span class="session-head-title">合规会话</span>
        <el-button type="primary" size="small" plain @click="startNewSession">+ 新会话</el-button>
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
    </div>

    <!-- 中栏：主问答对话区 -->
    <div class="gov-card chat-panel">
      <div class="chat-toolbar">
        <div class="toolbar-left">
          <span class="toolbar-label">检索：</span>
          <el-radio-group v-model="strategy" size="small">
            <el-radio-button value="hybrid_rerank">混合+重排</el-radio-button>
            <el-radio-button value="bm25_only">BM25</el-radio-button>
            <el-radio-button value="vector_only">纯向量</el-radio-button>
          </el-radio-group>
        </div>
        <div class="toolbar-left">
          <span class="toolbar-label">思考额度：</span>
          <el-radio-group v-model="thinkingLevel" size="small">
            <el-radio-button value="off" title="关闭思考，max_tokens=900，极速省流 (1x)">关闭</el-radio-button>
            <el-radio-button value="low" title="低思考推理，max_tokens=1400，轻量消耗 (~1.5x)">低</el-radio-button>
            <el-radio-button value="medium" title="中思考均衡推理，max_tokens=2600，推荐 (~2.5x)">中</el-radio-button>
            <el-radio-button value="high" title="高思考多条款深度交叉核验，max_tokens=4096，高消耗 (~4x)">高</el-radio-button>
          </el-radio-group>
        </div>
        <div class="toolbar-left">
          <span class="toolbar-label">模式：</span>
          <el-radio-group v-model="qaMode" size="small">
            <el-radio-button value="strict">严格合规</el-radio-button>
            <el-radio-button value="general">制度+通用</el-radio-button>
          </el-radio-group>
        </div>
      </div>

      <div class="quick-prompts">
        <span class="prompt-label">快捷体验：</span>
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
          <div class="empty-icon">GP</div>
          <h3>政企制度合规智能问答助手</h3>
          <p>
            当前身份：<strong>{{ auth.user?.displayName }}</strong>（{{ auth.user?.departmentLabel }} · {{ auth.user?.clearanceLabel }}）<br />
            试试先问 <strong>“你好”</strong> 或 <strong>“我能查哪些制度”</strong>，或直接体验多轮追问（如问完深圳住宿标准后接着问 <strong>“那部门经理呢？”</strong>）。
          </p>
        </div>

        <div v-for="(msg, idx) in messages" :key="msg.id || idx" class="msg-block" :class="msg.role">
          <div class="msg-bubble">
            <div class="msg-meta">
              <span class="msg-sender">{{ msg.role === 'user' ? auth.user?.displayName : 'GovPolicyRAG 合规助手' }}</span>
              <span v-if="msg.meta" class="msg-tags">
                <el-tag v-if="msg.meta.intent === 'general_chat'" type="warning" size="small" effect="plain">
                  通用协作回复（非制度依据）
                </el-tag>
                <el-tag v-else-if="msg.meta.intent && msg.meta.intent !== 'policy_qa'" type="primary" size="small" effect="plain">
                  智能引导
                </el-tag>
                <el-tag v-if="msg.meta.desensitized" type="warning" size="small" effect="dark">
                  已脱敏: {{ (msg.meta.desensitizeTypes || []).join(', ') }}
                </el-tag>
                <el-tag v-if="msg.meta.refused" type="danger" size="small" effect="dark">
                  合规拒答 / 越权拦截
                </el-tag>
                <el-tag v-else-if="msg.meta.citations?.length" type="success" size="small" effect="plain">
                  溯源 {{ msg.meta.citations.length }} 条 · 置信度 {{ ((msg.meta.maxConfidence || 0) * 100).toFixed(0) }}%
                </el-tag>
                <el-tag v-if="msg.meta.cacheHit" type="success" size="small" effect="dark">
                  ⚡ 权限隔离缓存命中 (0 tok<span v-if="msg.meta.usage?.savedTokens"> · 省 {{ msg.meta.usage.savedTokens }}</span>)
                </el-tag>
                <el-tag v-if="msg.meta.slowQuery" type="danger" size="small" effect="plain">
                  慢查询 ≥3.5s
                </el-tag>
                <el-tag v-if="!msg.meta.cacheHit && msg.meta.usage && msg.meta.usage.totalTokens > 0" size="small" type="info" effect="plain">
                  思考:{{ thinkLabel(msg.meta.thinkingLevel) }} · {{ msg.meta.usage.totalTokens }} tok<span v-if="msg.meta.usage.reasoningTokens > 0">(思{{ msg.meta.usage.reasoningTokens }})</span> · ≈¥{{ Number(msg.meta.usage.estimatedCostCny || 0).toFixed(4) }}
                </el-tag>
                <span class="meta-text">{{ msg.meta.latencyMs }}ms · {{ msg.meta.llmProvider }} · {{ msg.meta.traceId }}</span>
              </span>
            </div>

            <!-- 全链路安全合规流水线追踪条 -->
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

            <div v-if="msg.meta?.rewrittenQuery" class="rewrite-alert">
              多轮上下文消解：已结合上文重构检索问句 → <code>{{ msg.meta.rewrittenQuery }}</code>
            </div>

            <div v-if="msg.meta?.desensitized" class="mask-alert">
              PII 脱敏网关拦截：敏感明文已掩码后再送检 → <code>{{ msg.meta.questionMasked }}</code>
            </div>

            <details v-if="msg.meta?.reasoningContent || msg.streaming" class="reasoning-box" :open="msg.streaming && !msg.content">
              <summary class="reasoning-summary">
                <span v-if="msg.streaming && !msg.content">🧠 正在深度思考中（档位：{{ thinkLabel(msg.meta?.thinkingLevel) }}）...</span>
                <span v-else-if="msg.meta?.reasoningContent">🧠 深度思考推理过程（档位：{{ thinkLabel(msg.meta?.thinkingLevel) }} · 思考消耗 {{ msg.meta?.usage?.reasoningTokens ?? '流式' }} tokens，点击展开/收起）</span>
                <span v-else>⚡ 正在检索并生成合规解答...</span>
              </summary>
              <div v-if="msg.meta?.reasoningContent" class="reasoning-text">{{ msg.meta.reasoningContent }}</div>
            </details>

            <div class="msg-text" v-html="msg.role === 'assistant' ? renderMarkdown(msg.content) : escapeUser(msg.content)"></div>
            <span v-if="msg.streaming" class="stream-cursor">▍</span>

            <!-- 引用快捷按钮 -->
            <div v-if="msg.meta?.citations?.length" class="msg-citations-bar">
              <span class="cite-hint">原文依据：</span>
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

            <!-- 回答质量反馈闭环 (👍/👎) -->
            <div v-if="msg.role === 'assistant' && msg.id" class="feedback-bar">
              <span class="fb-label">回答质量反馈：</span>
              <el-button
                size="small"
                :type="msg.feedback === 'UP' ? 'success' : 'default'"
                :plain="msg.feedback !== 'UP'"
                @click="submitThumb(msg, 'UP')"
              >
                👍 准确有依据
              </el-button>
              <el-button
                size="small"
                :type="msg.feedback === 'DOWN' ? 'danger' : 'default'"
                :plain="msg.feedback !== 'DOWN'"
                @click="openDownDialog(msg)"
              >
                👎 有误 / 需优化
              </el-button>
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
          placeholder="输入制度问题、多轮追问（如“那部门经理呢？”）或含手机号/工号测试脱敏，Enter 发送..."
          @keydown.enter.exact.prevent="handleSend"
        />
        <el-button v-if="!sending" type="primary" class="send-btn" @click="handleSend">
          发送提问
        </el-button>
        <el-button v-else type="danger" plain class="send-btn" @click="stopStreaming">
          停止生成
        </el-button>
      </div>
    </div>

    <!-- 右栏：原文条款溯源抽屉面板 -->
    <div class="gov-card citation-panel">
      <div class="citation-header">
        <h3>原文条款溯源</h3>
        <el-tag size="small" type="info">{{ activeCitations.length }} 条</el-tag>
      </div>
      <div v-if="activeCitations.length === 0" class="citation-empty">
        发起制度合规提问后，此处实时展示命中的原文条款、密级与置信度；点击任意卡片可打开<strong>制度全文阅读器并自动高亮定位该条</strong>。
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
          <div class="cit-actions">
            <el-button link type="primary" size="small" @click.stop="openFullDoc(c.docId, c.articleNo)">
              阅读制度全文并定位 {{ c.articleNo }} →
            </el-button>
          </div>
        </div>
      </div>
    </div>

    <!-- 制度全文高亮阅读器抽屉 -->
    <el-drawer v-model="readerVisible" :title="`制度全文阅读 · ${readerDoc?.title || ''}`" size="52%">
      <div v-if="readerLoading" style="padding: 24px">正在加载经权限校验的制度原文...</div>
      <div v-else-if="readerDoc" class="reader-body">
        <div class="reader-meta">
          <el-tag size="small" type="info">{{ readerDoc.docCode }}</el-tag>
          <el-tag :class="`security-badge-${readerDoc.securityLevel}`" size="small" effect="plain">{{ readerDoc.securityLabel }}</el-tag>
          <el-tag size="small" effect="plain">{{ readerDoc.departmentLabel }}</el-tag>
          <span class="reader-date">生效日期：{{ readerDoc.effectiveDate || '-' }}</span>
        </div>
        <div class="reader-content" v-html="highlightedFullText"></div>
      </div>
    </el-drawer>

    <!-- 点踩纠错反馈弹窗 -->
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
  { label: '寒暄与权限引导', tagType: 'info' as const, question: '你好，我当前可以查哪些制度？' },
  { label: '差旅住宿标准', tagType: 'success' as const, question: '普通员工出差去深圳，住宿费报销限额每天最高多少钱？' },
  { label: '多轮追问演示', tagType: 'primary' as const, question: '那部门经理呢？' },
  { label: 'PII 脱敏测试', tagType: 'warning' as const, question: '我工号EMP20260088，手机号13812345678，请问晚上加班到几点可以报销打车费？' },
  { label: '机密越权拦截', tagType: 'danger' as const, question: '单笔500万元以上的大额资金支付需要提交党委会和董事会审批吗？' },
  { label: '库外防幻觉拒答', tagType: 'info' as const, question: '请推荐三只明年涨幅最高的新能源科技股票。' }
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
  grid-template-columns: 218px 1fr 350px;
  gap: 14px;
  height: calc(100vh - 96px);
}
.session-sidebar {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.session-head {
  padding: 12px 12px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.session-head-title {
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}
.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.session-empty {
  text-align: center;
  color: #94a3b8;
  font-size: 12.5px;
  padding: 24px 8px;
}
.session-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 9px 10px;
  border-radius: 7px;
  cursor: pointer;
  font-size: 12.5px;
  color: #334155;
  border: 1px solid transparent;
}
.session-item:hover {
  background: #f1f5f9;
}
.session-item.active {
  background: #eff6ff;
  border-color: #bfdbfe;
  color: #1d4ed8;
  font-weight: 600;
}
.session-item-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.session-del {
  color: #94a3b8;
  flex-shrink: 0;
}
.session-del:hover {
  color: #ef4444;
}
.chat-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.chat-toolbar {
  padding: 10px 14px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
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
  padding: 8px 14px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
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
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.empty-guide {
  margin: auto;
  text-align: center;
  max-width: 520px;
  color: #475569;
  line-height: 1.75;
}
.empty-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: linear-gradient(135deg, #2563eb, #0ea5e9);
  color: #fff;
  font-weight: 700;
  font-size: 18px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
}
.empty-guide h3 {
  margin: 4px 0 8px;
  color: #0f172a;
}
.msg-block {
  display: flex;
}
.msg-block.user {
  justify-content: flex-end;
}
.msg-bubble {
  max-width: 90%;
  padding: 13px 16px;
  border-radius: 12px;
  font-size: 13.8px;
}
.msg-block.user .msg-bubble {
  background: linear-gradient(135deg, #1d4ed8, #2563eb);
  color: #ffffff;
}
.msg-block.assistant .msg-bubble {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  color: #1e293b;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.04);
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
.pipeline-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
  padding: 8px 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}
.pipe-step {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  padding: 3px 8px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid #e2e8f0;
}
.pipe-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.pipe-ok .pipe-dot { background: #10b981; }
.pipe-warn .pipe-dot { background: #f59e0b; }
.pipe-blocked .pipe-dot { background: #ef4444; }
.pipe-name {
  font-weight: 600;
  color: #1e293b;
}
.pipe-detail {
  color: #64748b;
  max-width: 210px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rewrite-alert {
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #1e40af;
  border-radius: 6px;
  padding: 6px 10px;
  font-size: 12px;
  margin-bottom: 8px;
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
.reasoning-box {
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 10px;
}
.reasoning-summary {
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  user-select: none;
}
.reasoning-text {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed #cbd5e1;
  font-size: 12.5px;
  line-height: 1.65;
  color: #64748b;
  white-space: pre-wrap;
}
.stream-cursor {
  display: inline-block;
  color: #2563eb;
  font-weight: 700;
  animation: blink-cur 0.9s steps(2, start) infinite;
}
@keyframes blink-cur {
  to { visibility: hidden; }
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
.feedback-bar {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid #f1f5f9;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.fb-label {
  font-size: 12px;
  color: #94a3b8;
}
.fb-note {
  font-size: 12px;
  color: #64748b;
}
.input-bar {
  padding: 10px 14px;
  border-top: 1px solid #e2e8f0;
  display: flex;
  gap: 10px;
  align-items: flex-end;
}
.send-btn {
  height: 52px;
  padding: 0 20px;
}
.citation-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.citation-header {
  padding: 12px 14px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.citation-header h3 {
  margin: 0;
  font-size: 14.5px;
}
.citation-empty {
  padding: 26px 16px;
  color: #64748b;
  font-size: 13px;
  line-height: 1.75;
}
.citation-list {
  flex: 1;
  overflow-y: auto;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.citation-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 11px;
  cursor: pointer;
  background: #fff;
  transition: all 0.15s;
}
.citation-card.highlighted {
  border-color: #2563eb;
  background: #eff6ff;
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
  background: rgba(255, 255, 255, 0.85);
  padding: 8px;
  border-radius: 6px;
  border-left: 3px solid #2563eb;
}
.cit-actions {
  margin-top: 8px;
  text-align: right;
}
.reader-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid #e2e8f0;
}
.reader-date {
  margin-left: auto;
  font-size: 12px;
  color: #64748b;
}
.reader-content {
  font-size: 14px;
  line-height: 1.85;
  color: #1e293b;
}
:deep(.reader-heading) {
  font-weight: 700;
  font-size: 16px;
  color: #0f254b;
  margin: 14px 0 6px;
}
:deep(.reader-line) {
  padding: 2px 6px;
  border-radius: 4px;
}
:deep(.reader-hl) {
  background: #fef3c7;
  border-left: 4px solid #d97706;
  padding: 8px 10px;
  font-weight: 600;
  margin: 6px 0;
}
</style>
