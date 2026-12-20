import axios from 'axios'
import { ElMessage } from 'element-plus'

export interface ApiEnvelope<T = any> {
  code: number
  message: string
  data: T
  traceId: string
  timestamp: string
}

export interface UserProfile {
  id: number
  username: string
  displayName: string
  role: 'EMPLOYEE' | 'MANAGER' | 'ADMIN'
  department: string
  departmentLabel: string
  clearanceLevel: number
  clearanceCode: string
  clearanceLabel: string
}

export interface CitationItem {
  chunkId: string
  docId: number
  docCode: string
  docTitle: string
  department: string
  securityLevel: number
  chapter: string
  articleNo: string
  snippet: string
  score: number
}

export interface PipelineStepItem {
  step: string
  status: 'ok' | 'warn' | 'blocked'
  detail: string
  durationMs: number
}

export interface TokenUsageInfo {
  promptTokens: number
  completionTokens: number
  reasoningTokens: number
  totalTokens: number
  estimatedCostCny: number
  savedTokens?: number
}

export interface QaAskResponse {
  sessionId: number
  messageId: number
  traceId: string
  intent: 'greeting' | 'capability_help' | 'policy_qa' | 'general_chat'
  rewrittenQuery: string | null
  answer: string
  reasoningContent?: string | null
  thinkingLevel?: 'off' | 'low' | 'medium' | 'high'
  usage?: TokenUsageInfo | null
  refused: boolean
  refusalReason: string | null
  desensitized: boolean
  desensitizeTypes: string[]
  questionMasked: string
  retrievalStrategy: string
  llmProvider: string
  latencyMs: number
  cacheHit?: boolean
  slowQuery?: boolean
  authorizedPoolSize: number
  maxConfidence: number
  citations: CitationItem[]
  pipelineSteps: PipelineStepItem[]
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 45000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('govrag_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (resp) => {
    if (resp.config.responseType === 'blob') {
      return resp
    }
    const body = resp.data as ApiEnvelope
    if (body && typeof body.code === 'number' && body.code !== 200) {
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message || 'Request failed'))
    }
    return resp
  },
  (err) => {
    const status = err?.response?.status
    const msg = err?.response?.data?.message || err.message || '网络请求异常'
    if (status === 401) {
      localStorage.removeItem('govrag_token')
      localStorage.removeItem('govrag_user')
      if (!window.location.pathname.startsWith('/login')) {
        window.location.href = '/login'
      }
    }
    ElMessage.error(msg)
    return Promise.reject(err)
  }
)

export const authApi = {
  demoAccounts: () => http.get<ApiEnvelope<any[]>>('/auth/demo-accounts').then((r) => r.data.data),
  login: (username: string, password: string) =>
    http.post<ApiEnvelope<{ token: string; user: UserProfile }>>('/auth/login', { username, password }).then((r) => r.data.data),
  me: () => http.get<ApiEnvelope<UserProfile>>('/auth/me').then((r) => r.data.data)
}

export const healthApi = {
  check: () => http.get<ApiEnvelope<any>>('/health').then((r) => r.data.data)
}

export const dashboardApi = {
  overview: () => http.get<ApiEnvelope<any>>('/dashboard/overview').then((r) => r.data.data)
}

export const sessionApi = {
  list: () => http.get<ApiEnvelope<any[]>>('/sessions').then((r) => r.data.data),
  create: (title?: string) => http.post<ApiEnvelope<any>>('/sessions', { title }).then((r) => r.data.data),
  messages: (id: number) => http.get<ApiEnvelope<any[]>>(`/sessions/${id}/messages`).then((r) => r.data.data),
  remove: (id: number) => http.delete<ApiEnvelope<any>>(`/sessions/${id}`).then((r) => r.data.data)
}

export const qaApi = {
  ask: (
    question: string,
    strategy = 'hybrid_rerank',
    topK = 5,
    sessionId?: number | null,
    qaMode: 'strict' | 'general' = 'strict',
    thinkingLevel: 'off' | 'low' | 'medium' | 'high' = 'medium'
  ) =>
    http.post<ApiEnvelope<QaAskResponse>>('/qa/ask', {
      question,
      strategy,
      qaMode,
      thinkingLevel,
      topK,
      sessionId: sessionId || undefined
    }).then((r) => r.data.data),
  askStream: async (
    payload: {
      question: string
      strategy: string
      qaMode: 'strict' | 'general'
      thinkingLevel: 'off' | 'low' | 'medium' | 'high'
      topK: number
      sessionId?: number | null
    },
    handlers: {
      onGateway?: (ev: any) => void
      onMeta?: (ev: any) => void
      onReasoningDelta?: (delta: string) => void
      onContentDelta?: (delta: string) => void
      onDone?: (data: QaAskResponse) => void
      onError?: (msg: string) => void
    },
    signal?: AbortSignal
  ) => {
    const token = localStorage.getItem('govrag_token')
    const resp = await fetch('/api/v1/qa/ask/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      body: JSON.stringify({
        question: payload.question,
        strategy: payload.strategy,
        qaMode: payload.qaMode,
        thinkingLevel: payload.thinkingLevel,
        topK: payload.topK,
        sessionId: payload.sessionId || undefined
      }),
      signal
    })
    if (!resp.ok || !resp.body) {
      const errText = await resp.text().catch(() => '')
      throw new Error(errText || `流式请求失败 (HTTP ${resp.status})`)
    }
    const reader = resp.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''

    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split(/\r?\n/)
      buffer = lines.pop() || ''
      for (const rawLine of lines) {
        const line = rawLine.trim()
        if (!line.startsWith('data:')) continue
        const jsonStr = line.slice(5).trim()
        if (!jsonStr || jsonStr === '[DONE]') continue
        try {
          const ev = JSON.parse(jsonStr)
          if (ev.type === 'gateway') handlers.onGateway?.(ev)
          else if (ev.type === 'meta') handlers.onMeta?.(ev)
          else if (ev.type === 'reasoning_delta') handlers.onReasoningDelta?.(ev.delta || '')
          else if (ev.type === 'content_delta') handlers.onContentDelta?.(ev.delta || '')
          else if (ev.type === 'done') handlers.onDone?.(ev.data)
          else if (ev.type === 'error') handlers.onError?.(ev.message || '流式生成失败')
        } catch {
          // ignore partial non-JSON lines
        }
      }
    }
  },
  feedback: (messageId: number, feedback: 'UP' | 'DOWN', note?: string) =>
    http.post<ApiEnvelope<any>>(`/qa/messages/${messageId}/feedback`, { feedback, note }).then((r) => r.data.data)
}

export const docApi = {
  list: (params?: Record<string, any>) =>
    http.get<ApiEnvelope<any[]>>('/documents', { params }).then((r) => r.data.data),
  detail: (id: number) =>
    http.get<ApiEnvelope<any>>(`/documents/${id}`).then((r) => r.data.data),
  upload: (formData: FormData) =>
    http.post<ApiEnvelope<any>>('/documents/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }).then((r) => r.data.data),
  chunks: (id: number) =>
    http.get<ApiEnvelope<any[]>>(`/documents/${id}/chunks`).then((r) => r.data.data),
  updateStatus: (id: number, status: 'ACTIVE' | 'INACTIVE') =>
    http.patch<ApiEnvelope<any>>(`/documents/${id}/status`, { status }).then((r) => r.data.data),
  remove: (id: number) =>
    http.delete<ApiEnvelope<any>>(`/documents/${id}`).then((r) => r.data.data),
  syncAll: () =>
    http.post<ApiEnvelope<any>>('/documents/sync-all').then((r) => r.data.data)
}

export const userAdminApi = {
  list: () => http.get<ApiEnvelope<any[]>>('/users').then((r) => r.data.data),
  create: (payload: Record<string, any>) => http.post<ApiEnvelope<any>>('/users', payload).then((r) => r.data.data),
  update: (id: number, payload: Record<string, any>) => http.patch<ApiEnvelope<any>>(`/users/${id}`, payload).then((r) => r.data.data),
  matrix: () => http.get<ApiEnvelope<any>>('/users/permission-matrix').then((r) => r.data.data)
}

export const auditApi = {
  logs: (params?: Record<string, any>) =>
    http.get<ApiEnvelope<any>>('/audit/logs', { params }).then((r) => r.data.data),
  stats: () =>
    http.get<ApiEnvelope<any>>('/audit/stats').then((r) => r.data.data),
  exportCsv: (params?: Record<string, any>) =>
    http.get('/audit/logs/export', { params, responseType: 'blob' })
}

export const evalApi = {
  runs: () => http.get<ApiEnvelope<any[]>>('/eval/runs').then((r) => r.data.data),
  run: (runName?: string, topK = 5) =>
    http.post<ApiEnvelope<any>>('/eval/run', { runName, topK }).then((r) => r.data.data),
  detail: (id: number) => http.get<ApiEnvelope<any>>(`/eval/runs/${id}`).then((r) => r.data.data)
}

export const settingsApi = {
  getAi: () => http.get<ApiEnvelope<any>>('/settings/ai').then((r) => r.data.data),
  updateAi: (payload: Record<string, any>) => http.put<ApiEnvelope<any>>('/settings/ai', payload).then((r) => r.data.data),
  testAi: () => http.post<ApiEnvelope<any>>('/settings/ai/test').then((r) => r.data.data)
}

export const reviewApi = {
  list: () => http.get<ApiEnvelope<any[]>>('/reviews').then((r) => r.data.data),
  detail: (id: number) => http.get<ApiEnvelope<any>>(`/reviews/${id}`).then((r) => r.data.data),
  analyze: (formData: FormData) =>
    http.post<ApiEnvelope<any>>('/reviews/analyze', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }).then((r) => r.data.data),
  exportHtml: (id: number) => http.get(`/reviews/${id}/report`, { responseType: 'blob' }),
  remove: (id: number) => http.delete<ApiEnvelope<any>>(`/reviews/${id}`).then((r) => r.data.data)
}

export const cacheApi = {
  stats: () => http.get<ApiEnvelope<any>>('/cache/stats').then((r) => r.data.data),
  clear: () => http.post<ApiEnvelope<any>>('/cache/clear').then((r) => r.data.data)
}
