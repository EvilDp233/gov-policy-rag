<template>
  <el-container class="layout-root">
    <el-aside width="242px" class="sidebar">
      <div class="brand">
        <BrandSeal :size="36" variant="dark" />
        <div class="brand-copy">
          <div class="brand-title-row">
            <span class="brand-title">GovPolicyRAG</span>
            <span class="brand-ver mono">v3.0</span>
          </div>
          <div class="brand-sub">政企制度合规与审稽平台</div>
        </div>
      </div>

      <div class="menu-scroll">
        <div class="menu-group-label">合规工作区</div>
        <el-menu
          :default-active="route.path"
          router
          background-color="transparent"
          text-color="#c9d1dd"
          active-text-color="#ffffff"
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
            <div class="menu-group-label" style="margin-top: 20px">安全治理与评测</div>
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

      <div class="sidebar-footer">
        <div class="status-row">
          <span class="dot" :class="aiHealthy ? 'dot-ok' : 'dot-warn'"></span>
          <span>检索引擎 {{ aiHealthy ? '在线' : '离线' }}</span>
          <span class="chunk-pill mono num" v-if="healthInfo?.aiService">
            {{ healthInfo.aiService.chunkCount ?? 0 }} 切片
          </span>
        </div>
        <div class="status-meta mono" v-if="healthInfo?.aiService" :title="modelChannelLabel">
          {{ modelChannelLabel }}
        </div>
      </div>
    </el-aside>

    <el-container class="right-shell">
      <el-header class="topbar">
        <div class="topbar-left">
          <h1 class="page-heading">{{ route.meta.title || '工作台' }}</h1>
          <span class="topbar-sep" aria-hidden="true"></span>
          <span v-if="auth.user" class="clearance-stamp" :class="`security-badge-${auth.user.clearanceLevel}`">
            <span class="stamp-dot"></span>
            {{ auth.user.clearanceLabel }}
          </span>
          <span v-if="auth.user" class="dept-chip">
            {{ auth.user.departmentLabel }}
          </span>
        </div>

        <div class="topbar-right">
          <el-dropdown trigger="click" @command="handleSwitchRole">
            <el-button size="small" class="role-btn">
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

          <div class="user-chip">
            <span class="user-avatar">{{ avatarInitial }}</span>
            <span class="user-name">{{ auth.user?.displayName }}</span>
          </div>
          <el-button size="small" text class="logout-btn" @click="handleLogout">退出</el-button>
        </div>
      </el-header>

      <el-main class="main-content">
        <router-view />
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
    return '离线溯源（未配 Key）'
  }
  return ai.llmProvider === 'ollama'
    ? `Ollama / ${ai.llmModel}`
    : ai.llmProvider === 'openai_compat'
      ? `API / ${ai.llmModel}`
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
}

.sidebar {
  background: var(--shell-ink);
  color: var(--shell-text);
  display: flex;
  flex-direction: column;
  border-right: 1px solid #0b121c;
  height: 100vh;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 16px 16px 15px;
  border-bottom: 1px solid var(--shell-border);
  flex-shrink: 0;
}

.brand-copy {
  min-width: 0;
}

.brand-title-row {
  display: flex;
  align-items: center;
  gap: 7px;
}

.brand-title {
  font-family: var(--font-serif);
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.03em;
  color: #f7f4ec;
}

.brand-ver {
  font-size: 10.5px;
  padding: 1px 5px;
  border-radius: 3px;
  background: rgba(196, 43, 28, 0.22);
  border: 1px solid rgba(224, 92, 79, 0.35);
  color: #f8b4ad;
}

.brand-sub {
  font-size: 11.5px;
  color: var(--shell-muted);
  margin-top: 2px;
}

.menu-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 16px 10px;
}

.menu-group-label {
  font-size: 11px;
  font-weight: 600;
  color: #6f7f94;
  padding: 0 12px 7px;
  letter-spacing: 0.06em;
}

.side-menu {
  border-right: none;
}

.side-menu .el-menu-item {
  height: 40px;
  line-height: 40px;
  border-radius: var(--radius-sm);
  margin-bottom: 3px;
  font-size: 13.5px;
  transition: background-color 150ms var(--ease-operate), color 150ms var(--ease-operate);
}

.side-menu .el-menu-item:hover {
  background: rgba(235, 228, 214, 0.07) !important;
  color: #f7f4ec !important;
}

.side-menu .el-menu-item.is-active {
  background: var(--shell-ink-elevated) !important;
  color: #ffffff !important;
  font-weight: 600;
  box-shadow: inset 0 0 0 1px rgba(235, 228, 214, 0.14);
}

.side-menu .el-menu-item.is-active :deep(.el-icon) {
  color: #e86a5e;
}

.sidebar-footer {
  padding: 13px 15px 14px;
  border-top: 1px solid var(--shell-border);
  font-size: 12px;
  color: #d6dde8;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.18);
}

.status-row {
  display: flex;
  align-items: center;
  gap: 7px;
  font-weight: 500;
}

.chunk-pill {
  margin-left: auto;
  font-size: 11px;
  color: #a9b6c7;
  background: rgba(255, 255, 255, 0.06);
  padding: 1px 6px;
  border-radius: 4px;
}

.status-meta {
  font-size: 11px;
  color: var(--shell-muted);
  margin-top: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.dot-ok {
  background: #34d399;
}

.dot-warn {
  background: #f59e0b;
}

.right-shell {
  height: 100vh;
  overflow: hidden;
}

.topbar {
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border-hairline);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  height: 56px;
  flex-shrink: 0;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.page-heading {
  font-size: 16px;
  font-weight: 600;
  margin: 0;
  color: var(--ink-primary);
  letter-spacing: -0.01em;
  white-space: nowrap;
}

.topbar-sep {
  width: 1px;
  height: 16px;
  background: var(--border-hairline);
  margin: 0 2px;
  flex-shrink: 0;
}

.clearance-stamp {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  font-size: 12px;
  line-height: 1.5;
  white-space: nowrap;
}

.stamp-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.dept-chip {
  font-size: 12px;
  color: var(--ink-secondary);
  background: var(--bg-recessed);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-xs);
  padding: 2px 8px;
  line-height: 1.5;
  white-space: nowrap;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.role-btn {
  border-color: var(--border-strong);
  color: var(--ink-primary);
  background: var(--bg-subtle);
}

.role-btn:hover {
  border-color: var(--indigo);
  color: var(--indigo);
  background: var(--indigo-tint);
}

.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding-left: 8px;
  border-left: 1px solid var(--border-hairline);
}

.user-avatar {
  width: 26px;
  height: 26px;
  border-radius: var(--radius-xs);
  background: var(--indigo);
  color: #ffffff;
  font-size: 12px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.user-name {
  font-size: 13px;
  color: var(--ink-primary);
  font-weight: 500;
  white-space: nowrap;
}

.logout-btn {
  color: var(--ink-muted);
}

.logout-btn:hover {
  color: var(--cinnabar);
}

.main-content {
  padding: 20px 24px;
  overflow-y: auto;
  background: var(--bg-canvas);
}
</style>
