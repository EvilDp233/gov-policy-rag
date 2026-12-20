<template>
  <el-container class="layout-root">
    <!-- 暖奶手账风轻盈侧边栏 -->
    <el-aside width="248px" class="sidebar">
      <div class="brand" @click="router.push('/dashboard')">
        <BrandSeal :size="40" />
        <div class="brand-copy">
          <div class="brand-title-row">
            <span class="brand-title">GovPolicyRAG</span>
            <svg class="sparkle-ico" viewBox="0 0 24 24" fill="#F2B93B" aria-hidden="true">
              <path d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z" />
            </svg>
          </div>
          <div class="brand-sub">政企合规工作台 · v3.0</div>
        </div>
      </div>

      <div class="menu-scroll">
        <div class="menu-group-label">
          <span class="group-dot dot-coral"></span>
          日常合规工作区
        </div>
        <el-menu
          :default-active="route.path"
          router
          background-color="transparent"
          text-color="#6e5749"
          active-text-color="#d25c37"
          class="side-menu"
        >
          <el-menu-item index="/dashboard">
            <el-icon><Odometer /></el-icon>
            <span>合规总览工作台</span>
          </el-menu-item>
          <el-menu-item index="/chat">
            <el-icon><ChatDotRound /></el-icon>
            <span>合规智能问答</span>
          </el-menu-item>
          <el-menu-item index="/review">
            <el-icon><Checked /></el-icon>
            <span>合同合规审查</span>
          </el-menu-item>
          <el-menu-item index="/documents">
            <el-icon><Document /></el-icon>
            <span>制度知识库</span>
          </el-menu-item>

          <template v-if="auth.isAdmin">
            <div class="menu-group-label" style="margin-top: 20px">
              <span class="group-dot dot-mint"></span>
              安全治理与评测
            </div>
            <el-menu-item index="/rbac">
              <el-icon><UserFilled /></el-icon>
              <span>RBAC 权限矩阵</span>
            </el-menu-item>
            <el-menu-item index="/audit">
              <el-icon><List /></el-icon>
              <span>全链路安全审计</span>
            </el-menu-item>
            <el-menu-item index="/evaluation">
              <el-icon><DataAnalysis /></el-icon>
              <span>离线质量评测</span>
            </el-menu-item>
            <el-menu-item index="/settings">
              <el-icon><Setting /></el-icon>
              <span>模型与安全配置</span>
            </el-menu-item>
          </template>
        </el-menu>
      </div>

      <!-- 奶油薄荷态 AI 引擎状态卡片 -->
      <div class="sidebar-footer">
        <div class="engine-bubble" :class="aiHealthy ? 'engine-ok' : 'engine-warn'">
          <div class="status-row">
            <span class="pulse-dot" :class="aiHealthy ? 'dot-ok' : 'dot-warn'"></span>
            <span class="status-text">AI 引擎{{ aiHealthy ? '运行中' : '离线' }}</span>
            <span v-if="healthInfo?.aiService" class="chunk-pill mono num">
              {{ healthInfo.aiService.chunkCount ?? 0 }} 条
            </span>
          </div>
          <div v-if="healthInfo?.aiService" class="status-meta mono" :title="modelChannelLabel">
            {{ modelChannelLabel }}
          </div>
        </div>
      </div>
    </el-aside>

    <el-container class="right-shell">
      <el-header class="topbar">
        <div class="topbar-left">
          <h1 class="page-heading">{{ route.meta.title || '工作台' }}</h1>
          <span v-if="auth.user" class="clearance-pill" :class="`security-badge-${auth.user.clearanceLevel}`">
            <span class="pill-dot"></span>
            {{ auth.user.clearanceLabel }}
          </span>
          <span v-if="auth.user" class="dept-pill">
            {{ auth.user.departmentLabel }}
          </span>
        </div>

        <div class="topbar-right">
          <el-dropdown trigger="click" @command="handleSwitchRole">
            <el-button size="small" class="btn-butter">
              <el-icon style="margin-right: 5px"><Switch /></el-icon>
              切换演示身份
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="emp_zhang">张明 · 研发部 · 公开 (PUBLIC)</el-dropdown-item>
                <el-dropdown-item command="mgr_li">李华 · 采购部 · 内部 (INTERNAL)</el-dropdown-item>
                <el-dropdown-item command="fin_admin">王强 · 财务风控 · 机密 (CONFIDENTIAL)</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <div class="user-pill">
            <span class="user-avatar">{{ avatarInitial }}</span>
            <span class="user-name">{{ auth.user?.displayName }}</span>
          </div>
          <el-button size="small" plain type="danger" class="logout-btn" @click="handleLogout">退出</el-button>
        </div>
      </el-header>

      <el-main class="main-content">
        <router-view v-slot="{ Component }">
          <transition name="page-glide" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
import { useAuthStore } from '@/stores/auth'
import { healthApi } from '@/api/client'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const healthInfo = ref<any>(null)

const aiHealthy = computed(() => healthInfo.value?.aiService?.status === 'UP')
const avatarInitial = computed(() => (auth.user?.displayName || 'U').slice(0, 1))
const modelChannelLabel = computed(() => {
  const ai = healthInfo.value?.aiService
  if (!ai) return '-'
  if (ai.llmProvider === 'openai_compat' && !ai.hasApiKey) {
    return '离线原文溯源'
  }
  return ai.llmProvider === 'ollama'
    ? `Ollama · ${ai.llmModel}`
    : ai.llmProvider === 'openai_compat'
      ? `API · ${ai.llmModel}`
      : '离线原文溯源'
})

async function loadHealth() {
  try {
    healthInfo.value = await healthApi.check()
  } catch {
    healthInfo.value = null
  }
}

async function handleSwitchRole(username: string) {
  try {
    const user = await auth.switchDemoAccount(username)
    ElMessage.success(`已切换身份：${user.displayName}（${user.clearanceLabel}）`)
    if (!auth.isAdmin && route.meta.requiresAdmin) {
      router.push('/dashboard')
    } else {
      window.location.reload()
    }
  } catch {
    // handled by interceptor
  }
}

function handleLogout() {
  auth.logout()
  router.push('/login')
}

onMounted(loadHealth)
</script>

<style scoped>
.layout-root {
  height: 100vh;
  overflow: hidden;
  background: transparent;
}

.sidebar {
  background: var(--bg-surface);
  color: var(--ink-primary);
  display: flex;
  flex-direction: column;
  border-right: 1.5px solid var(--border-caramel);
  box-shadow: 4px 0 20px -10px rgba(173, 120, 72, 0.14);
  height: 100vh;
  z-index: 5;
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 18px 16px 16px;
  border-bottom: 1.5px dashed var(--border-caramel);
  flex-shrink: 0;
  cursor: pointer;
}

.brand-copy {
  min-width: 0;
}

.brand-title-row {
  display: flex;
  align-items: center;
  gap: 5px;
}

.brand-title {
  font-size: 16.5px;
  font-weight: 800;
  letter-spacing: 0.01em;
  color: var(--ink-primary);
}

.sparkle-ico {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
}

.brand-sub {
  font-size: 11.5px;
  color: var(--ink-muted);
  margin-top: 2px;
}

.menu-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 16px 12px;
}

.menu-group-label {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--ink-muted);
  padding: 0 12px 8px;
}

.group-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.dot-coral {
  background: #eb8563;
}

.dot-mint {
  background: #44b185;
}

.side-menu {
  border-right: none;
}

.side-menu .el-menu-item {
  height: 42px;
  line-height: 42px;
  border-radius: var(--radius-pill);
  margin-bottom: 5px;
  font-size: 13.5px;
  font-weight: 600;
  border: 1.5px solid transparent;
  transition:
    transform 200ms var(--ease-spring),
    background-color 180ms ease,
    border-color 180ms ease,
    box-shadow 180ms ease;
}

.side-menu .el-menu-item:hover {
  background: var(--bg-warm) !important;
  color: var(--ink-primary) !important;
  transform: translateX(3px);
}

.side-menu .el-menu-item.is-active {
  background: linear-gradient(135deg, #fff1e6 0%, #ffe6d5 100%) !important;
  color: var(--coral-hover) !important;
  border-color: var(--coral-border);
  box-shadow: 0 3px 0 #f2c4ae;
}

.side-menu .el-menu-item.is-active :deep(.el-icon) {
  color: var(--coral);
}

.sidebar-footer {
  padding: 12px 14px 16px;
  flex-shrink: 0;
}

.engine-bubble {
  border-radius: 16px;
  padding: 11px 13px;
  border: 1.5px solid;
  transition: transform 200ms var(--ease-spring);
}

.engine-bubble:hover {
  transform: translateY(-2px);
}

.engine-ok {
  background: var(--mint-tint);
  border-color: var(--mint-border);
  color: var(--mint);
}

.engine-warn {
  background: var(--butter-tint);
  border-color: var(--butter-border);
  color: var(--butter-ink);
}

.status-row {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  font-weight: 700;
}

.chunk-pill {
  margin-left: auto;
  font-size: 11px;
  background: rgba(255, 255, 255, 0.78);
  padding: 1px 8px;
  border-radius: var(--radius-pill);
}

.status-meta {
  font-size: 11px;
  margin-top: 5px;
  opacity: 0.85;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pulse-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.dot-ok {
  background: #22a06b;
  box-shadow: 0 0 0 3px rgba(34, 160, 107, 0.2);
}

.dot-warn {
  background: #d98a18;
}

.right-shell {
  height: 100vh;
  overflow: hidden;
  background: transparent;
}

.topbar {
  background: rgba(255, 253, 249, 0.86);
  backdrop-filter: blur(10px);
  border-bottom: 1.5px solid var(--border-caramel);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  height: 62px;
  flex-shrink: 0;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.page-heading {
  font-size: 17px;
  font-weight: 800;
  margin: 0;
  color: var(--ink-primary);
  white-space: nowrap;
}

.clearance-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 11px;
  font-size: 12px;
  white-space: nowrap;
}

.pill-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.dept-pill {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-secondary);
  background: var(--bg-recessed);
  border: 1.5px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  padding: 3px 11px;
  white-space: nowrap;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: var(--bg-warm);
  border: 1.5px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  padding: 3px 12px 3px 4px;
}

.user-avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: linear-gradient(135deg, #f39570, #df6a45);
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.user-name {
  font-size: 13px;
  color: var(--ink-primary);
  font-weight: 600;
  white-space: nowrap;
}

.main-content {
  padding: 20px 24px 28px;
  overflow-y: auto;
  background: transparent;
}
</style>
