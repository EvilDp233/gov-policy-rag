<template>
  <el-container class="layout-root">
    <el-aside width="244px" class="sidebar">
      <div class="brand">
        <div class="brand-logo">GP</div>
        <div>
          <div class="brand-title">GovPolicyRAG</div>
          <div class="brand-sub">政企制度合规问答平台 v2.0</div>
        </div>
      </div>

      <div class="menu-scroll">
        <div class="menu-group-label">核心业务工作区</div>
        <el-menu
          :default-active="route.path"
          router
          background-color="transparent"
          text-color="#cbd5e1"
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
          <el-menu-item index="/documents">
            <el-icon><Document /></el-icon>
            <span>制度知识库</span>
          </el-menu-item>
          <el-menu-item index="/review">
            <el-icon><Checked /></el-icon>
            <span>合同合规审查</span>
          </el-menu-item>

          <template v-if="auth.isAdmin">
            <div class="menu-group-label" style="margin-top: 16px">安全治理与评测中心</div>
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
          <span>AI 检索引擎：{{ aiHealthy ? '在线运行' : '未连接' }}</span>
        </div>
        <div class="status-meta" v-if="healthInfo?.aiService">
          切片索引：{{ healthInfo.aiService.chunkCount ?? 0 }} 条
          <br />
          模型通道：{{ modelChannelLabel }}
        </div>
      </div>
    </el-aside>

    <el-container class="right-shell">
      <el-header class="topbar">
        <div class="topbar-left">
          <h2 class="page-heading">{{ route.meta.title || '工作台' }}</h2>
          <el-tag
            v-if="auth.user"
            :class="`security-badge-${auth.user.clearanceLevel}`"
            size="small"
            effect="plain"
          >
            当前密级：{{ auth.user.clearanceLabel }}
          </el-tag>
          <el-tag v-if="auth.user" type="info" size="small" effect="plain">
            部门：{{ auth.user.departmentLabel }}
          </el-tag>
        </div>

        <div class="topbar-right">
          <el-dropdown @command="handleSwitchRole">
            <el-button size="small" plain type="primary">
              <el-icon style="margin-right: 4px"><Switch /></el-icon>
              一键切换演示角色
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="emp_zhang">张明 · 研发部 · 公开 (PUBLIC)</el-dropdown-item>
                <el-dropdown-item command="mgr_li">李华 · 采购部 · 内部 (INTERNAL)</el-dropdown-item>
                <el-dropdown-item command="fin_admin">王强 · 财务风控 · 机密 (CONFIDENTIAL)</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <span class="user-name">{{ auth.user?.displayName }}</span>
          <el-button size="small" text type="danger" @click="handleLogout">退出</el-button>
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
import { useAuthStore } from '@/stores/auth'
import { healthApi } from '@/api/client'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const healthInfo = ref<any>(null)

const aiHealthy = computed(() => healthInfo.value?.aiService?.status === 'UP')
const modelChannelLabel = computed(() => {
  const ai = healthInfo.value?.aiService
  if (!ai) return '-'
  if (ai.llmProvider === 'openai_compat' && !ai.hasApiKey) {
    return '离线原文溯源（未配 Key）'
  }
  return ai.llmProvider === 'ollama'
    ? `Ollama (${ai.llmModel})`
    : ai.llmProvider === 'openai_compat'
      ? `云端 (${ai.llmModel})`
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
  background: linear-gradient(180deg, #0b1830 0%, #0f1f3d 100%);
  color: #fff;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #1e3358;
  height: 100vh;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 18px 18px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  flex-shrink: 0;
}
.brand-logo {
  width: 38px;
  height: 38px;
  border-radius: 9px;
  background: linear-gradient(135deg, #2563eb, #0ea5e9);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 16px;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.4);
}
.brand-title {
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.3px;
}
.brand-sub {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 2px;
}
.menu-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 14px 10px;
}
.menu-group-label {
  font-size: 11px;
  color: #64748b;
  padding: 0 12px 6px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}
.side-menu {
  border-right: none;
}
.side-menu .el-menu-item {
  height: 44px;
  line-height: 44px;
  border-radius: 8px;
  margin-bottom: 4px;
}
.side-menu .el-menu-item:hover {
  background: rgba(255, 255, 255, 0.08) !important;
}
.side-menu .el-menu-item.is-active {
  background: linear-gradient(90deg, #1d4ed8, #2563eb) !important;
  font-weight: 600;
}
.sidebar-footer {
  padding: 14px 16px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 12px;
  color: #cbd5e1;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.16);
}
.status-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 500;
}
.status-meta {
  font-size: 11.5px;
  color: #94a3b8;
  margin-top: 6px;
  line-height: 1.55;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.dot-ok {
  background: #22c55e;
  box-shadow: 0 0 8px #22c55e;
}
.dot-warn {
  background: #f59e0b;
}
.right-shell {
  height: 100vh;
  overflow: hidden;
}
.topbar {
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  height: 60px;
  flex-shrink: 0;
}
.topbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
}
.page-heading {
  font-size: 17px;
  font-weight: 600;
  margin: 0;
  color: #0f172a;
}
.topbar-right {
  display: flex;
  align-items: center;
  gap: 14px;
}
.user-name {
  font-size: 13px;
  color: #334155;
  font-weight: 500;
}
.main-content {
  padding: 18px 22px;
  overflow-y: auto;
  background: #f4f6fa;
}
</style>
