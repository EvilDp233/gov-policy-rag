import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi, type UserProfile } from '@/api/client'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(localStorage.getItem('govrag_token') || '')
  const user = ref<UserProfile | null>(
    (() => {
      try {
        const raw = localStorage.getItem('govrag_user')
        return raw ? JSON.parse(raw) : null
      } catch {
        return null
      }
    })()
  )

  const isAuthenticated = computed(() => Boolean(token.value && user.value))
  const isAdmin = computed(() => user.value?.role === 'ADMIN')
  const canUpload = computed(() => user.value?.role === 'ADMIN' || user.value?.role === 'MANAGER')

  async function login(username: string, password: string) {
    const res = await authApi.login(username, password)
    token.value = res.token
    user.value = res.user
    localStorage.setItem('govrag_token', res.token)
    localStorage.setItem('govrag_user', JSON.stringify(res.user))
    return res.user
  }

  async function switchDemoAccount(username: string) {
    return login(username, 'GovRag@2026')
  }

  function logout() {
    token.value = ''
    user.value = null
    localStorage.removeItem('govrag_token')
    localStorage.removeItem('govrag_user')
  }

  return { token, user, isAuthenticated, isAdmin, canUpload, login, switchDemoAccount, logout }
})
