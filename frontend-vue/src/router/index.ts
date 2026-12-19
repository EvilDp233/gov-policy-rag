import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/LoginView.vue')
    },
    {
      path: '/',
      component: () => import('@/layout/MainLayout.vue'),
      redirect: '/chat',
      meta: { requiresAuth: true },
      children: [
        {
          path: 'chat',
          name: 'Chat',
          component: () => import('@/views/ChatView.vue'),
          meta: { title: '合规智能问答' }
        },
        {
          path: 'documents',
          name: 'Documents',
          component: () => import('@/views/DocumentsView.vue'),
          meta: { title: '制度知识库管理' }
        },
        {
          path: 'audit',
          name: 'Audit',
          component: () => import('@/views/AuditLogsView.vue'),
          meta: { title: '安全审计日志', requiresAdmin: true }
        },
        {
          path: 'evaluation',
          name: 'Evaluation',
          component: () => import('@/views/EvaluationView.vue'),
          meta: { title: '离线质量评测看板', requiresAdmin: true }
        }
      ]
    }
  ]
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return '/login'
  }
  if (to.path === '/login' && auth.isAuthenticated) {
    return '/chat'
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return '/chat'
  }
  return true
})

export default router
