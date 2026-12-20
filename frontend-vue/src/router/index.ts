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
      redirect: '/dashboard',
      meta: { requiresAuth: true },
      children: [
        {
          path: 'dashboard',
          name: 'Dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { title: '合规总览工作台' }
        },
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
          path: 'review',
          name: 'ComplianceReview',
          component: () => import('@/views/ComplianceReviewView.vue'),
          meta: { title: '合同与采购智能合规审查' }
        },
        {
          path: 'rbac',
          name: 'RbacMatrix',
          component: () => import('@/views/RbacMatrixView.vue'),
          meta: { title: 'RBAC 用户与权限矩阵', requiresAdmin: true }
        },
        {
          path: 'audit',
          name: 'Audit',
          component: () => import('@/views/AuditLogsView.vue'),
          meta: { title: '全链路安全审计', requiresAdmin: true }
        },
        {
          path: 'evaluation',
          name: 'Evaluation',
          component: () => import('@/views/EvaluationView.vue'),
          meta: { title: '离线评测看板', requiresAdmin: true }
        },
        {
          path: 'settings',
          name: 'Settings',
          component: () => import('@/views/SettingsView.vue'),
          meta: { title: '模型与安全策略配置', requiresAdmin: true }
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
    return '/dashboard'
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return '/dashboard'
  }
  return true
})

export default router
