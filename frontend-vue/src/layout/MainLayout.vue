<template>
  <el-container class="layout-root">
    <el-aside width="236px" class="sidebar">
      <div class="brand">
        <div class="brand-logo">GP</div>
        <div>
          <div class="brand-title">GovPolicyRAG</div>
          <div class="brand-sub">政企制度合规问答平台</div>
        </div>
      </div>

      <el-menu
        :default-active="route.path"
        router
        background-color="#0f1f3d"
        text-color="#cbd5e1"
        active-text-color="#ffffff"
        class="side-menu"
      >
        <el-menu-item index="/chat">
          <el-icon><ChatDotRound /></el-icon>
          <span>合规智能问答</span>
        </el-menu-item>
        <el-menu-item index="/documents">
          <el-icon><Document /></el-icon>
          <span>制度知识库</span>
        </el-menu-item>
        <el-menu-item v-if="auth.isAdmin" index="/audit">
          <el-icon><List /></el-icon>
          <span>全链路审计日志</span>
        </el-menu-item>
        <el-menu-item v-if="auth.isAdmin" index="/evaluation">
          <el-icon><DataAnalysis /></el-icon>
          <span>离线评测看板</span>
        </el-menu-item>
      </el-menu>

      <div class="sidebar-footer">
        <div class="status-row">
          <span class="dot" :class="aiHealthy ? 'dot-ok' : 'dot-warn'"></span>
          <span>AI 检索引擎：{{ aiHealthy ? '在线' : '离线' }}</span>
        </div>
        <div class="status-meta" v-if="healthInfo?.aiService">
          切片库：{{ healthInfo.aiService.chunkCount ?? 0 }} 条 · {{ healthInfo.aiService.llmProvider }}
        </div>
      </div>
    </el-aside>

    <el-container>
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
    if (!auth.isAdmin && (route.path === '/audit' || route.path === '/evaluation')) {
      router.push('/chat')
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
}
.sidebar {
  background: #0f1f3d;
  color: #fff;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #1e3358;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.brand-logo {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  background: linear-gradient(135deg, #2563eb, #0ea5e9);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 16px;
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
.side-menu {
  border-right: none;
  flex: 1;
  padding-top: 10px;
}
.side-menu .el-menu-item.is-active {
  background: linear-gradient(90deg, #1d4ed8, #2563eb) !important;
  border-radius: 6px;
  margin: 0 10px;
}
.sidebar-footer {
  padding: 14px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 12px;
  color: #cbd5e1;
}
.status-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.status-meta {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 6px;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.dot-ok {
  background: #22c55e;
  box-shadow: 0 0 6px #22c55e;
}
.dot-warn {
  background: #f59e0b;
}
.topbar {
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  height: 60px;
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
  padding: 20px 24px;
  overflow-y: auto;
}
</style>
