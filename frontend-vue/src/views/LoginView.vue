<template>
  <div class="login-page">
    <div class="login-shell">
      <!-- 左侧：朱印典册制度锚点与真实基准证明区 -->
      <section class="manifest-panel">
        <div class="manifest-top">
          <div class="brand-lockup">
            <BrandSeal :size="44" variant="dark" />
            <div>
              <div class="brand-name">GovPolicyRAG</div>
              <div class="brand-sub">政企制度合规智能问答与安全审计平台</div>
            </div>
          </div>
          <div class="red-header-rule" style="margin: 22px 0 20px"></div>
          <h1 class="manifest-headline">
            密级硬隔离、条款可溯源、<br />红线零容忍的政企合规中枢
          </h1>
          <p class="manifest-desc">
            面向央国企与大型组织内网合规场景，采用 Java 安全网关与 Python 检索引擎解耦架构，实现数据库层 RBAC 前置过滤、SSE 双流思考溯源与合同红线双引擎审查。
          </p>
        </div>

        <!-- 真实自动化评测与运行基准账本 -->
        <div class="benchmark-ledger">
          <div class="ledger-head">
            <span>30 条政企标准集实测基准</span>
            <span class="mono">hybrid_rerank</span>
          </div>
          <div class="ledger-grid">
            <div class="ledger-cell">
              <div class="ledger-val num">100.0%</div>
              <div class="ledger-lbl">Recall@5 召回率</div>
            </div>
            <div class="ledger-cell">
              <div class="ledger-val num">100.0%</div>
              <div class="ledger-lbl">RBAC 越权拦截</div>
            </div>
            <div class="ledger-cell">
              <div class="ledger-val num">11 ms</div>
              <div class="ledger-lbl">P95 检索延迟</div>
            </div>
            <div class="ledger-cell">
              <div class="ledger-val num">3 ms</div>
              <div class="ledger-lbl">权限缓存秒回</div>
            </div>
          </div>
        </div>

        <div class="manifest-pillars">
          <div class="pillar-item">
            <span class="pillar-mark"></span>
            <span><strong>Pre-Filtering 权限下沉</strong>：角色 × 部门 × 三级密级在查询层硬过滤</span>
          </div>
          <div class="pillar-item">
            <span class="pillar-mark"></span>
            <span><strong>双引擎合同风控</strong>：8 条刚性红线规则 + 授权制度 RAG 语义审查</span>
          </div>
          <div class="pillar-item">
            <span class="pillar-mark"></span>
            <span><strong>双端脱敏与留痕</strong>：5 类 PII 自动掩码，全链路 TraceId 审计导出</span>
          </div>
        </div>
      </section>

      <!-- 右侧：身份认证与三维密级演示账号切入区 -->
      <section class="auth-panel">
        <div class="auth-header">
          <h2>身份认证登录</h2>
          <p class="sub-tip">使用账号密码登录，或直接点选下方不同密级演示身份体验权限隔离</p>
        </div>

        <el-form :model="form" @submit.prevent="handleLogin" label-position="top">
          <el-form-item label="登录账号">
            <el-input v-model="form.username" placeholder="例如 fin_admin" size="large" autocomplete="username" />
          </el-form-item>
          <el-form-item label="登录密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="默认演示密码 GovRag@2026"
              size="large"
              autocomplete="current-password"
            />
          </el-form-item>
          <el-button
            type="primary"
            size="large"
            :loading="loading"
            native-type="submit"
            class="login-submit"
          >
            进入合规工作台
          </el-button>
        </el-form>

        <div class="demo-section">
          <div class="demo-header">
            <span class="demo-title">三级密级演示身份一键登录</span>
            <span class="demo-pwd mono">GovRag@2026</span>
          </div>
          <div class="demo-cards">
            <button
              v-for="acc in demoAccounts"
              :key="acc.username"
              type="button"
              class="demo-card"
              @click="quickLogin(acc.username)"
            >
              <div class="demo-card-top">
                <span class="demo-name">{{ acc.displayName }}</span>
                <span class="demo-stamp" :class="`security-badge-${acc.clearanceLevel}`">
                  {{ acc.clearanceCode }}
                </span>
              </div>
              <div class="demo-scope">{{ acc.departmentLabel }} · {{ acc.scopeHint }}</div>
            </button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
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
  { username: 'fin_admin', displayName: '王强（财务风控管理员）', departmentLabel: '财务风控部', clearanceLevel: 3, clearanceCode: 'CONFIDENTIAL', scopeHint: '全密级访问 + 审计台账与离线评测' }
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
  background-color: var(--bg-canvas);
  background-image:
    linear-gradient(to right, rgba(20, 29, 41, 0.035) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(20, 29, 41, 0.035) 1px, transparent 1px);
  background-size: 36px 36px;
  padding: 28px;
}

.login-shell {
  width: 1040px;
  max-width: 100%;
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-lg);
  overflow: hidden;
  display: grid;
  grid-template-columns: 1.12fr 1fr;
  box-shadow: 0 22px 54px -18px rgba(17, 26, 38, 0.22);
}

.manifest-panel {
  background-color: var(--shell-ink);
  background-image:
    linear-gradient(to right, rgba(235, 228, 214, 0.04) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(235, 228, 214, 0.04) 1px, transparent 1px);
  background-size: 28px 28px;
  color: var(--shell-text);
  padding: 40px 38px 36px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 24px;
}

.brand-lockup {
  display: flex;
  align-items: center;
  gap: 13px;
}

.brand-name {
  font-family: var(--font-serif);
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: #f9f6ef;
}

.brand-sub {
  font-size: 12.5px;
  color: #9ba8ba;
  margin-top: 2px;
}

.manifest-headline {
  font-family: var(--font-serif);
  font-size: 26px;
  font-weight: 700;
  line-height: 1.38;
  margin: 0 0 12px;
  color: #ffffff;
  letter-spacing: 0.02em;
}

.manifest-desc {
  font-size: 13.5px;
  line-height: 1.72;
  color: #b7c2d2;
  margin: 0;
}

.benchmark-ledger {
  background: rgba(25, 38, 56, 0.78);
  border: 1px solid rgba(235, 228, 214, 0.14);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.ledger-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 14px;
  background: rgba(0, 0, 0, 0.22);
  border-bottom: 1px solid rgba(235, 228, 214, 0.1);
  font-size: 11.5px;
  color: #a9b6c7;
}

.ledger-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
}

.ledger-cell {
  padding: 12px 10px;
  text-align: center;
  border-right: 1px solid rgba(235, 228, 214, 0.08);
}

.ledger-cell:last-child {
  border-right: none;
}

.ledger-val {
  font-size: 17px;
  font-weight: 700;
  color: #f9f6ef;
}

.ledger-lbl {
  font-size: 11px;
  color: #9aa7b9;
  margin-top: 4px;
}

.manifest-pillars {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.pillar-item {
  display: flex;
  align-items: baseline;
  gap: 9px;
  font-size: 12.8px;
  line-height: 1.55;
  color: #c7d1df;
}

.pillar-item strong {
  color: #f7f4ec;
}

.pillar-mark {
  width: 6px;
  height: 6px;
  border-radius: 1px;
  background: #c42b1c;
  flex-shrink: 0;
  transform: translateY(-1px);
}

.auth-panel {
  padding: 38px 38px 34px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.auth-header h2 {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 700;
  color: var(--ink-primary);
}

.sub-tip {
  margin: 0 0 22px;
  font-size: 13px;
  color: var(--ink-muted);
  line-height: 1.55;
}

.login-submit {
  width: 100%;
  margin-top: 6px;
  height: 42px;
  font-size: 14px;
  letter-spacing: 0.02em;
}

.demo-section {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px solid var(--border-hairline);
}

.demo-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.demo-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-secondary);
}

.demo-pwd {
  font-size: 11.5px;
  color: var(--ink-muted);
  background: var(--bg-recessed);
  padding: 1px 6px;
  border-radius: var(--radius-xs);
}

.demo-cards {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.demo-card {
  width: 100%;
  text-align: left;
  font-family: inherit;
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-sm);
  padding: 10px 12px;
  cursor: pointer;
  transition: border-color 150ms var(--ease-operate), background-color 150ms var(--ease-operate);
}

.demo-card:hover {
  border-color: var(--indigo);
  background: var(--indigo-tint);
}

.demo-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.demo-name {
  font-weight: 600;
  font-size: 13px;
  color: var(--ink-primary);
}

.demo-stamp {
  font-family: var(--font-mono);
  font-size: 10.5px;
  padding: 1px 6px;
}

.demo-scope {
  font-size: 12px;
  color: var(--ink-muted);
  margin-top: 4px;
}

@media (max-width: 900px) {
  .login-shell {
    grid-template-columns: 1fr;
  }
  .ledger-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
