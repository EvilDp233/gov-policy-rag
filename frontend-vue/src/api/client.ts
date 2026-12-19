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

export interface QaAskResponse {
  traceId: string
  answer: string
  refused: boolean
  refusalReason: string | null
  desensitized: boolean
  desensitizeTypes: string[]
  questionMasked: string
  retrievalStrategy: string
  llmProvider: string
  latencyMs: number
  citations: CitationItem[]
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

export const qaApi = {
  ask: (question: string, strategy = 'hybrid_rerank', topK = 5) =>
    http.post<ApiEnvelope<QaAskResponse>>('/qa/ask', { question, strategy, topK }).then((r) => r.data.data)
}

export const docApi = {
  list: (params?: Record<string, any>) =>
    http.get<ApiEnvelope<any[]>>('/documents', { params }).then((r) => r.data.data),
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
