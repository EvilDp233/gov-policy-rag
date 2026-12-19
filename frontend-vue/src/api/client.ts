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
