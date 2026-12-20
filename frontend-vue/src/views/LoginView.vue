<template>
  <div class="login-page">
    <div class="login-theme-bar">
      <ThemeSwitcher />
    </div>

    <div class="login-shell">
      <section class="story-panel">
        <div class="story-top">
          <div class="brand-row">
            <BrandSeal :size="48" />
            <div>
              <div class="brand-name-row">
                <span class="brand-name">GovPolicyRAG</span>
                <svg v-if="theme.mode === 'storybook'" class="sparkle-star" viewBox="0 0 24 24" fill="#F2B93B" aria-hidden="true">
                  <path d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z" />
                </svg>
              </div>
              <div class="brand-sub">政企制度合规智能问答、合同排雷与安全审计平台</div>
            </div>
          </div>

          <!-- 三主题自适应矢量合规盾牌插画 -->
          <div class="illus-stage" aria-hidden="true">
            <svg viewBox="0 0 380 156" fill="none" xmlns="http://www.w3.org/2000/svg" class="illus-svg">
              <circle cx="52" cy="36" r="24" :fill="illus.orb1" />
              <circle cx="332" cy="40" r="18" :fill="illus.orb2" />
              <circle cx="312" cy="126" r="12" :fill="illus.orb3" />
              <g class="float-slow">
                <rect x="34" y="34" width="112" height="86" rx="14" :fill="illus.cardBg" :stroke="illus.cardStroke" stroke-width="1.8" />
                <rect x="46" y="48" width="44" height="10" rx="5" :fill="illus.pillA" />
                <rect x="46" y="66" width="84" height="7" rx="3.5" :fill="illus.line1" />
                <rect x="46" y="80" width="70" height="7" rx="3.5" :fill="illus.line2" />
                <rect x="46" y="94" width="54" height="14" rx="7" :fill="illus.pillOkBg" />
                <circle cx="56" cy="101" r="3.5" :fill="illus.check" />
              </g>
              <g class="float-mid">
                <rect x="148" y="20" width="88" height="114" rx="20" :fill="illus.shieldHalo" />
                <path
                  d="M192 26C177 33 163 36 155 37V74C155 98 171 116 192 125C213 116 229 98 229 74V37C221 36 207 33 192 26Z"
                  :fill="illus.cardBg"
                  :stroke="illus.accent"
                  stroke-width="2.8"
                />
                <path
                  d="M192 38C181 43 171 45 165 46V74C165 92 177 106 192 113C207 106 219 92 219 74V46C213 45 203 43 192 38Z"
                  :fill="illus.shieldFill"
                />
                <path
                  d="M178 75L188 85L207 64"
                  :stroke="illus.check"
                  stroke-width="4.2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </g>
              <g class="float-slow-rev">
                <rect x="240" y="42" width="110" height="82" rx="14" :fill="illus.cardBg" :stroke="illus.cardStroke" stroke-width="1.8" />
                <rect x="252" y="56" width="52" height="10" rx="5" :fill="illus.pillB" />
                <rect x="252" y="74" width="82" height="7" rx="3.5" :fill="illus.line1" />
                <rect x="252" y="88" width="62" height="7" rx="3.5" :fill="illus.line2" />
                <rect x="252" y="102" width="60" height="12" rx="6" :fill="illus.pillC" />
              </g>
            </svg>
          </div>
        </div>

        <div class="metric-pills">
          <div class="mpill mpill-mint">
            <div class="mpill-val num">100%</div>
            <div class="mpill-lbl">Recall@5 召回</div>
          </div>
          <div class="mpill mpill-peach">
            <div class="mpill-val num">100%</div>
            <div class="mpill-lbl">RBAC 越权拦截</div>
          </div>
          <div class="mpill mpill-sky">
            <div class="mpill-val num">11 ms</div>
            <div class="mpill-lbl">P95 检索速度</div>
          </div>
          <div class="mpill mpill-butter">
            <div class="mpill-val num">3 ms</div>
            <div class="mpill-lbl">权限缓存秒回</div>
          </div>
        </div>

        <div class="story-highlights">
          <div class="hl-item">
            <span class="hl-check">✓</span>
            <span><strong>Pre-Filtering 硬隔离</strong>：部门 + 三级密级下沉至查询层，绝不越权</span>
          </div>
          <div class="hl-item">
            <span class="hl-check">✓</span>
            <span><strong>双引擎合同排雷</strong>：8 条刚性红线 + 授权制度 RAG + AI 语义深审</span>
          </div>
          <div class="hl-item">
            <span class="hl-check">✓</span>
            <span><strong>双通道流式思考</strong>：实时展开推理链，支持 4 档额度控制与 PII 脱敏</span>
          </div>
        </div>
      </section>

      <section class="auth-panel">
        <div class="auth-header">
          <h2>身份认证登录</h2>
          <p class="sub-tip">直接点选下方不同密级角色即可免输密码体验，也可手动输入账号</p>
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
            进入合规工作台 →
          </el-button>
        </el-form>

        <div class="demo-section">
          <div class="demo-header">
            <span class="demo-title">点卡片一键切入演示身份</span>
            <span class="demo-pwd mono">密码 GovRag@2026</span>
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
                <span class="demo-pill" :class="`security-badge-${acc.clearanceLevel}`">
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
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import BrandSeal from '@/components/BrandSeal.vue'
import ThemeSwitcher from '@/components/ThemeSwitcher.vue'
import { authApi } from '@/api/client'
import { useAuthStore } from '@/stores/auth'
import { useThemeStore } from '@/stores/theme'

const router = useRouter()
const auth = useAuthStore()
const theme = useThemeStore()

const illus = computed(() => {
  if (theme.mode === 'dark') {
    return {
      orb1: 'rgba(96, 152, 216, 0.14)',
      orb2: 'rgba(91, 200, 153, 0.14)',
      orb3: 'rgba(184, 158, 242, 0.14)',
      cardBg: '#1f2532',
      cardStroke: '#323c4f',
      pillA: '#2c384e',
      pillB: '#2d2944',
      pillC: '#2f2922',
      pillOkBg: 'rgba(91, 200, 153, 0.16)',
      line1: '#374257',
      line2: '#2a3345',
      shieldHalo: 'rgba(96, 152, 216, 0.12)',
      shieldFill: 'rgba(96, 152, 216, 0.14)',
      accent: '#6098d8',
      check: '#5bc899'
    }
  }
  if (theme.mode === 'clean') {
    return {
      orb1: '#edf2f8',
      orb2: '#edf7f2',
      orb3: '#f2f4f8',
      cardBg: '#ffffff',
      cardStroke: '#dde3ec',
      pillA: '#e8eef7',
      pillB: '#ececf6',
      pillC: '#eef2f7',
      pillOkBg: '#eaf6f0',
      line1: '#d9e1ec',
      line2: '#e9eef5',
      shieldHalo: 'rgba(37, 70, 115, 0.08)',
      shieldFill: '#eef3f9',
      accent: '#254673',
      check: '#166f4c'
    }
  }
  return {
    orb1: 'rgba(252, 231, 174, 0.65)',
    orb2: 'rgba(223, 245, 234, 0.85)',
    orb3: '#f2ebff',
    cardBg: '#fffdf9',
    cardStroke: '#ead6bc',
    pillA: '#fce7ae',
    pillB: '#f2ebff',
    pillC: '#ffede0',
    pillOkBg: '#e5f6ec',
    line1: '#e8d7c3',
    line2: '#f2e4d2',
    shieldHalo: 'rgba(223, 106, 69, 0.14)',
    shieldFill: '#fff0e8',
    accent: '#df6a45',
    check: '#1f825a'
  }
})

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
  padding: 28px;
  position: relative;
}

.login-theme-bar {
  position: fixed;
  top: 20px;
  right: 26px;
  z-index: 10;
}

.login-shell {
  width: 1020px;
  max-width: 100%;
  background: var(--bg-surface);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-lg);
  overflow: hidden;
  display: grid;
  grid-template-columns: 1.12fr 1fr;
  box-shadow: var(--shadow-float);
}

.story-panel {
  background: var(--bg-story-left);
  border-right: 1px var(--border-divider-style) var(--border-caramel);
  padding: 36px 34px 32px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 20px;
}

.brand-row {
  display: flex;
  align-items: center;
  gap: 14px;
}

.brand-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.brand-name {
  font-size: 22px;
  font-weight: 800;
  color: var(--ink-primary);
}

.sparkle-star {
  width: 18px;
  height: 18px;
}

.brand-sub {
  font-size: 13px;
  color: var(--ink-secondary);
  margin-top: 4px;
  line-height: 1.5;
}

.illus-stage {
  margin-top: 18px;
  background: var(--bg-surface);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-lg);
  padding: 10px 12px;
}

.illus-svg {
  width: 100%;
  height: auto;
  display: block;
}

.float-slow { animation: gentleFloat 4.8s ease-in-out infinite; }
.float-mid { animation: gentleFloat 4s ease-in-out infinite 0.5s; }
.float-slow-rev { animation: gentleFloat 5.2s ease-in-out infinite 1s; }

@keyframes gentleFloat {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-3.5px); }
}

.metric-pills {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.mpill {
  border-radius: var(--radius-md);
  padding: 12px 8px;
  text-align: center;
  border: 1px solid;
  transition: transform 200ms var(--ease-spring);
}

.mpill:hover {
  transform: translateY(-2px);
}

.mpill-mint { background: var(--mint-tint); border-color: var(--mint-border); color: var(--mint); }
.mpill-peach { background: var(--peach-tint); border-color: var(--peach-border); color: var(--peach); }
.mpill-sky { background: var(--sky-tint); border-color: var(--sky-border); color: var(--sky); }
.mpill-butter { background: var(--butter-tint); border-color: var(--butter-border); color: var(--butter-ink); }

.mpill-val {
  font-size: 17px;
  font-weight: 800;
}

.mpill-lbl {
  font-size: 11px;
  margin-top: 3px;
  opacity: 0.9;
}

.story-highlights {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.hl-item {
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 13px;
  color: var(--ink-secondary);
}

.hl-item strong {
  color: var(--ink-primary);
}

.hl-check {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--mint-tint);
  border: 1px solid var(--mint-border);
  color: var(--mint);
  font-size: 11px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.auth-panel {
  padding: 36px 36px 32px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  background: var(--bg-surface);
}

.auth-header h2 {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 800;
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
}

.demo-section {
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px var(--border-divider-style) var(--border-caramel);
}

.demo-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.demo-title {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink-secondary);
}

.demo-pwd {
  font-size: 11.5px;
  color: var(--ink-secondary);
  background: var(--bg-recessed);
  border: 1px solid var(--border-caramel);
  padding: 2px 9px;
  border-radius: var(--radius-pill);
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
  background: var(--bg-warm);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-md);
  padding: 10px 13px;
  cursor: pointer;
  transition: transform 180ms var(--ease-spring), border-color 160ms ease, background-color 160ms ease;
}

.demo-card:hover {
  transform: translateY(-2px);
  border-color: var(--coral-border);
  background: var(--coral-tint);
}

.demo-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.demo-name {
  font-weight: 700;
  font-size: 13px;
  color: var(--ink-primary);
}

.demo-pill {
  font-family: var(--font-mono);
  font-size: 10.5px;
  padding: 1px 8px;
}

.demo-scope {
  font-size: 12px;
  color: var(--ink-secondary);
  margin-top: 4px;
}

@media (max-width: 920px) {
  .login-shell {
    grid-template-columns: 1fr;
  }
  .story-panel {
    border-right: none;
    border-bottom: 1px solid var(--border-caramel);
  }
  .metric-pills {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
