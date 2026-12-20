<template>
  <div class="login-page">
    <div class="login-shell">
      <!-- 左侧：奶油绘本风产品展板与实测指标胶囊 -->
      <section class="story-panel">
        <div class="story-top">
          <div class="brand-row">
            <BrandSeal :size="50" />
            <div>
              <div class="brand-name-row">
                <span class="brand-name">GovPolicyRAG 工作台</span>
                <svg class="sparkle-star" viewBox="0 0 24 24" fill="#F2B93B" aria-hidden="true">
                  <path d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z" />
                </svg>
              </div>
              <div class="brand-sub">把政企制度合规问答、合同排雷与安全审计装进一块温柔顺手的工作台</div>
            </div>
          </div>

          <!-- 手绘卡通风格合规盾牌与文档插画 -->
          <div class="illus-stage" aria-hidden="true">
            <svg viewBox="0 0 380 156" fill="none" xmlns="http://www.w3.org/2000/svg" class="illus-svg">
              <!-- Soft sunlit clouds & dots -->
              <circle cx="52" cy="36" r="24" fill="#FCE7AE" fill-opacity="0.65" />
              <circle cx="332" cy="40" r="18" fill="#DFF5EA" fill-opacity="0.85" />
              <circle cx="312" cy="126" r="12" fill="#F2EBFF" />
              <!-- Left floating policy card -->
              <g class="float-slow">
                <rect x="34" y="34" width="112" height="86" rx="16" fill="#FFFDF9" stroke="#EAD6BC" stroke-width="2" />
                <rect x="46" y="48" width="44" height="10" rx="5" fill="#FCE7AE" />
                <rect x="46" y="66" width="84" height="7" rx="3.5" fill="#E8D7C3" />
                <rect x="46" y="80" width="70" height="7" rx="3.5" fill="#F2E4D2" />
                <rect x="46" y="94" width="54" height="14" rx="7" fill="#E5F6EC" />
                <circle cx="56" cy="101" r="3.5" fill="#1F825A" />
              </g>
              <!-- Center clay compliance shield -->
              <g class="float-mid">
                <rect x="148" y="20" width="88" height="114" rx="22" fill="#DF6A45" fill-opacity="0.14" />
                <path
                  d="M192 26C177 33 163 36 155 37V74C155 98 171 116 192 125C213 116 229 98 229 74V37C221 36 207 33 192 26Z"
                  fill="#FFFDF9"
                  stroke="#DF6A45"
                  stroke-width="3"
                />
                <path
                  d="M192 38C181 43 171 45 165 46V74C165 92 177 106 192 113C207 106 219 92 219 74V46C213 45 203 43 192 38Z"
                  fill="#FFF0E8"
                />
                <path
                  d="M178 75L188 85L207 64"
                  stroke="#1F825A"
                  stroke-width="4.5"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </g>
              <!-- Right floating audit & contract card -->
              <g class="float-slow-rev">
                <rect x="240" y="42" width="110" height="82" rx="16" fill="#FFFDF9" stroke="#EAD6BC" stroke-width="2" />
                <rect x="252" y="56" width="52" height="10" rx="5" fill="#F2EBFF" />
                <rect x="252" y="74" width="82" height="7" rx="3.5" fill="#E8D7C3" />
                <rect x="252" y="88" width="62" height="7" rx="3.5" fill="#F2E4D2" />
                <rect x="252" y="102" width="60" height="12" rx="6" fill="#FFEDE0" />
              </g>
              <!-- Sparkles -->
              <path d="M132 18L134 23L139 25L134 27L132 32L130 27L125 25L130 23L132 18Z" fill="#F2B93B" />
              <path d="M254 22L255.6 26L259.6 27.6L255.6 29.2L254 33.2L252.4 29.2L248.4 27.6L252.4 26L254 22Z" fill="#DF6A45" />
            </svg>
          </div>
        </div>

        <!-- 四色粉彩实测基准卡 -->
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

      <!-- 右侧：柔和奶白登录卡片与一键演示身份 -->
      <section class="auth-panel">
        <div class="auth-header">
          <h2>欢迎回来，先选一个身份吧</h2>
          <p class="sub-tip">直接点选下方任意密级角色即可免输密码体验，也可手动输入账号</p>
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
  padding: 28px;
}

.login-shell {
  width: 1040px;
  max-width: 100%;
  background: var(--bg-surface);
  border: 1.5px solid var(--border-caramel);
  border-radius: 28px;
  overflow: hidden;
  display: grid;
  grid-template-columns: 1.12fr 1fr;
  box-shadow: 0 22px 50px -16px rgba(173, 120, 72, 0.24), 0 4px 0 #ead7bf;
}

.story-panel {
  background: linear-gradient(165deg, #fffdf8 0%, #fff4e4 100%);
  border-right: 1.5px dashed var(--border-caramel);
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
  background: #fffdf9;
  border: 1.5px solid var(--border-caramel);
  border-radius: 22px;
  padding: 10px 12px;
  box-shadow: inset 0 2px 10px rgba(230, 206, 178, 0.22);
}

.illus-svg {
  width: 100%;
  height: auto;
  display: block;
}

.float-slow {
  animation: gentleFloat 4.6s ease-in-out infinite;
}

.float-mid {
  animation: gentleFloat 3.8s ease-in-out infinite 0.5s;
}

.float-slow-rev {
  animation: gentleFloat 5s ease-in-out infinite 1s;
}

@keyframes gentleFloat {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-4px); }
}

.metric-pills {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.mpill {
  border-radius: 16px;
  padding: 12px 8px;
  text-align: center;
  border: 1.5px solid;
  transition: transform 220ms var(--ease-spring);
}

.mpill:hover {
  transform: translateY(-3px);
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
  opacity: 0.88;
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
  border: 1.5px solid var(--mint-border);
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
  height: 44px;
  font-size: 14.5px;
}

.demo-section {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1.5px dashed var(--border-caramel);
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
  color: var(--butter-ink);
  background: var(--butter-tint);
  border: 1px solid var(--butter-border);
  padding: 2px 9px;
  border-radius: var(--radius-pill);
}

.demo-cards {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.demo-card {
  width: 100%;
  text-align: left;
  font-family: inherit;
  background: var(--bg-warm);
  border: 1.5px solid var(--border-caramel);
  border-radius: 16px;
  padding: 11px 14px;
  cursor: pointer;
  box-shadow: 0 2px 0 #efe0cc;
  transition:
    transform 200ms var(--ease-spring),
    border-color 180ms ease,
    background-color 180ms ease,
    box-shadow 180ms ease;
}

.demo-card:hover {
  transform: translateY(-2.5px);
  border-color: var(--coral-border);
  background: var(--coral-tint);
  box-shadow: 0 6px 14px -4px rgba(223, 106, 69, 0.2), 0 3px 0 #f2c4ae;
}

.demo-card:active {
  transform: translateY(1px) scale(0.99);
}

.demo-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.demo-name {
  font-weight: 700;
  font-size: 13.5px;
  color: var(--ink-primary);
}

.demo-pill {
  font-family: var(--font-mono);
  font-size: 10.5px;
  padding: 2px 9px;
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
    border-bottom: 1.5px dashed var(--border-caramel);
  }
  .metric-pills {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
