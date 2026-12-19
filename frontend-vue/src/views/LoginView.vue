<template>
  <div class="login-page">
    <div class="login-shell">
      <div class="hero-panel">
        <div class="hero-badge">政企级 AI 工程实践</div>
        <h1>GovPolicyRAG</h1>
        <p class="hero-desc">
          面向央国企与大型组织内网的制度合规智能问答与安全审计平台。
        </p>
        <ul class="feature-list">
          <li><strong>RBAC 前置权限隔离</strong>：按部门 + 三级密级在检索引擎层硬过滤</li>
          <li><strong>条款级混合检索溯源</strong>：BM25 + 向量 + RRF 重排，附原文高亮与合规拒答</li>
          <li><strong>PII 双端脱敏与审计</strong>：手机号/身份证/银行卡自动掩码，TraceId 全链路追溯</li>
          <li><strong>自动化离线评测</strong>：一键对比纯向量与混合检索召回率、越权拦截率与耗时</li>
        </ul>
      </div>

      <div class="form-panel">
        <h2>系统登录</h2>
        <p class="sub-tip">选择下方演示角色一键登录，或输入账号密码</p>

        <el-form :model="form" @submit.prevent="handleLogin" label-position="top">
          <el-form-item label="用户名">
            <el-input v-model="form.username" placeholder="例如 fin_admin" size="large" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" type="password" show-password placeholder="默认演示密码 GovRag@2026" size="large" />
          </el-form-item>
          <el-button type="primary" size="large" :loading="loading" native-type="submit" style="width: 100%; margin-top: 6px">
            立即登录
          </el-button>
        </el-form>

        <div class="demo-section">
          <div class="demo-title">演示账号一键登录（密码统一为 GovRag@2026）</div>
          <div class="demo-cards">
            <div
              v-for="acc in demoAccounts"
              :key="acc.username"
              class="demo-card"
              @click="quickLogin(acc.username)"
            >
              <div class="demo-card-top">
                <span class="demo-name">{{ acc.displayName }}</span>
                <el-tag :class="`security-badge-${acc.clearanceLevel}`" size="small" effect="plain">
                  {{ acc.clearanceCode }}
                </el-tag>
              </div>
              <div class="demo-scope">{{ acc.departmentLabel }} · {{ acc.scopeHint }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '@/api/client'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

const loading = ref(false)
const form = ref({
  username: 'fin_admin',
  password: 'GovRag@2026'
})
const demoAccounts = ref<any[]>([
  { username: 'emp_zhang', displayName: '张明（普通员工）', departmentLabel: '研发部', clearanceLevel: 1, clearanceCode: 'PUBLIC', scopeHint: '仅可查公开级制度（如差旅报销）' },
  { username: 'mgr_li', displayName: '李华（采购经理）', departmentLabel: '采购与招投标部', clearanceLevel: 2, clearanceCode: 'INTERNAL', scopeHint: '可查公开级 + 全员内部 + 采购部制度' },
  { username: 'fin_admin', displayName: '王强（财务风控管理员）', departmentLabel: '财务风控部', clearanceLevel: 3, clearanceCode: 'CONFIDENTIAL', scopeHint: '全密级访问 + 审计日志与离线评测' }
])

async function handleLogin() {
  if (!form.value.username || !form.value.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const user = await auth.login(form.value.username, form.value.password)
    ElMessage.success(`欢迎回来，${user.displayName}`)
    router.push('/dashboard')
  } finally {
    loading.value = false
  }
}

async function quickLogin(username: string) {
  form.value.username = username
  form.value.password = 'GovRag@2026'
  await handleLogin()
}

onMounted(async () => {
  try {
    const list = await authApi.demoAccounts()
    if (list && list.length) demoAccounts.value = list
  } catch {
    // keep static fallback list
  }
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #0b1933 0%, #173464 55%, #1e40af 100%);
  padding: 24px;
}
.login-shell {
  width: 980px;
  max-width: 100%;
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.28);
}
.hero-panel {
  background: linear-gradient(160deg, #0f254b, #1d4ed8);
  color: #f8fafc;
  padding: 46px 38px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.hero-badge {
  display: inline-block;
  align-self: flex-start;
  padding: 4px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  font-size: 12px;
  margin-bottom: 16px;
}
.hero-panel h1 {
  font-size: 32px;
  margin: 0 0 12px;
}
.hero-desc {
  color: #dbeafe;
  line-height: 1.7;
  margin-bottom: 24px;
}
.feature-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  font-size: 13.5px;
  line-height: 1.6;
  color: #e2e8f0;
}
.form-panel {
  padding: 36px 34px;
}
.form-panel h2 {
  margin: 0 0 6px;
  font-size: 22px;
  color: #0f172a;
}
.sub-tip {
  margin: 0 0 20px;
  font-size: 13px;
  color: #64748b;
}
.demo-section {
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px dashed #e2e8f0;
}
.demo-title {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 10px;
}
.demo-cards {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.demo-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.demo-card:hover {
  border-color: #2563eb;
  background: #eff6ff;
}
.demo-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.demo-name {
  font-weight: 600;
  font-size: 13px;
  color: #1e293b;
}
.demo-scope {
  font-size: 12px;
  color: #64748b;
  margin-top: 4px;
}
</style>
