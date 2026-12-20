<template>
  <el-container class="layout-root">
    <el-aside width="244px" class="sidebar">
      <div class="brand" @click="router.push('/dashboard')">
        <BrandSeal :size="38" />
        <div class="brand-copy">
          <div class="brand-title-row">
            <span class="brand-title">GovPolicyRAG</span>
            <svg v-if="theme.mode === 'storybook'" class="sparkle-ico" viewBox="0 0 24 24" fill="#F2B93B" aria-hidden="true">
              <path d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z" />
            </svg>
            <span v-else class="ver-chip mono">v3.0</span>
          </div>
          <div class="brand-sub">政企制度合规与审计平台</div>
        </div>
      </div>

      <div class="menu-scroll">
        <div class="menu-group-label">
          <span v-if="theme.mode === 'storybook'" class="group-dot dot-coral"></span>
          合规工作区
        </div>
        <el-menu
          :default-active="route.path"
          router
          background-color="transparent"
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
              <span v-if="theme.mode === 'storybook'" class="group-dot dot-mint"></span>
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
          <span
            v-if="auth.user"
            class="clearance-pill"
            :class="`security-badge-${auth.user.clearanceLevel}`"
            :title="`${auth.user.clearanceLabel} · ${auth.user.departmentLabel}`"
          >
            <span class="pill-dot"></span>
            {{ auth.user.clearanceLabel }}
          </span>
          <span v-if="auth.user" class="dept-pill">
            {{ auth.user.departmentLabel }}
          </span>
        </div>

        <div class="topbar-right">
          <ThemeSwitcher />

          <el-dropdown trigger="click" @command="handleSwitchRole">
            <el-button size="small" class="btn-butter">
              <el-icon style="margin-right: 4px"><Switch /></el-icon>
              切换身份
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="emp_zhang">张明 · 研发部 · 公开 (PUBLIC)</el-dropdown-item>
                <el-dropdown-item command="mgr_li">李华 · 采购部 · 内部 (INTERNAL)</el-dropdown-item>
                <el-dropdown-item command="fin_admin">王强 · 财务风控 · 机密 (CONFIDENTIAL)</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <div class="user-pill" :title="auth.user?.displayName">
            <span class="user-avatar">{{ avatarInitial }}</span>
            <span class="user-name">{{ auth.user?.displayName }}</span>
          </div>
          <el-button size="small" plain type="danger" @click="handleLogout">退出</el-button>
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
import ThemeSwitcher from '@/components/ThemeSwitcher.vue'
import { useAuthStore } from '@/stores/auth'
import { useThemeStore } from '@/stores/theme'
import { healthApi } from '@/api/client'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const theme = useThemeStore()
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
  border-right: 1px solid var(--border-caramel);
  height: 100vh;
  z-index: 5;
  transition: background-color 220ms ease, border-color 220ms ease;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 16px 16px 15px;
  border-bottom: 1px var(--border-divider-style) var(--border-caramel);
  flex-shrink: 0;
  cursor: pointer;
}

.brand-copy {
  min-width: 0;
}

.brand-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.brand-title {
  font-size: 16px;
  font-weight: 800;
  color: var(--ink-primary);
}

.ver-chip {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: var(--radius-pill);
  background: var(--bg-recessed);
  border: 1px solid var(--border-caramel);
  color: var(--ink-muted);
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
  padding: 15px 10px;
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

.dot-coral { background: #eb8563; }
.dot-mint { background: #44b185; }

.side-menu {
  border-right: none;
}

.side-menu .el-menu-item {
  height: 40px;
  line-height: 40px;
  border-radius: var(--btn-radius);
  margin-bottom: 4px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-secondary);
  border: 1px solid transparent;
  transition:
    transform 180ms var(--ease-spring),
    background-color 160ms ease,
    border-color 160ms ease,
    color 160ms ease;
}

.side-menu .el-menu-item:hover {
  background: var(--bg-warm) !important;
  color: var(--ink-primary) !important;
  transform: translateX(2px);
}

.side-menu .el-menu-item.is-active {
  background: var(--nav-active-bg) !important;
  color: var(--coral) !important;
  border-color: var(--coral-border);
  box-shadow: var(--shadow-nav-active);
}

.side-menu .el-menu-item.is-active :deep(.el-icon) {
  color: var(--coral);
}

.sidebar-footer {
  padding: 12px 12px 14px;
  flex-shrink: 0;
}

.engine-bubble {
  border-radius: var(--radius-md);
  padding: 10px 12px;
  border: 1px solid;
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
  font-size: 12px;
  font-weight: 700;
}

.chunk-pill {
  margin-left: auto;
  font-size: 11px;
  background: var(--bg-surface);
  color: var(--ink-secondary);
  padding: 1px 7px;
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
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.dot-ok {
  background: var(--mint);
}

.dot-warn {
  background: var(--peach);
}

.right-shell {
  height: 100vh;
  overflow: hidden;
  background: transparent;
}

.topbar {
  background: var(--bg-topbar);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--border-caramel);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 22px;
  height: 60px;
  flex-shrink: 0;
  gap: 12px;
  transition: background-color 220ms ease, border-color 220ms ease;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  overflow: hidden;
}

.page-heading {
  font-size: 16.5px;
  font-weight: 700;
  margin: 0;
  color: var(--ink-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.clearance-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 10px;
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
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  padding: 2px 10px;
  white-space: nowrap;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  background: var(--bg-warm);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  padding: 3px 11px 3px 4px;
}

.user-avatar {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--avatar-bg);
  color: #ffffff;
  font-size: 11.5px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.user-name {
  font-size: 12.5px;
  color: var(--ink-primary);
  font-weight: 600;
  white-space: nowrap;
}

.main-content {
  padding: 20px 24px 28px;
  overflow-y: auto;
  background: transparent;
}

@media (max-width: 1280px) {
  .topbar {
    padding: 0 16px;
    gap: 8px;
  }

  .topbar-right {
    gap: 8px;
  }

  .dept-pill {
    display: none;
  }
}

@media (max-width: 1120px) {
  .user-name {
    display: none;
  }

  .user-pill {
    padding: 3px;
  }
}

@media (max-width: 1000px) {
  .clearance-pill {
    display: none;
  }
}
</style>
