<template>
  <div class="settings-page" v-loading="loading">
    <section class="gov-card cfg-card">
      <div class="cfg-head">
        <div>
          <h3>统一 LLM 适配器与合规拒答策略配置</h3>
          <p class="cfg-sub">
            在线热切换云端 OpenAI 兼容 API（DeepSeek / 通义千问 / Gemini）、本地私有化 Ollama（数据不出域）或离线原文溯源模式；保存后自动刷新权限隔离缓存。
          </p>
        </div>
        <div class="head-btns">
          <el-button class="btn-butter" :loading="testing" @click="testConnection">测试模型连通性</el-button>
          <el-button type="primary" :loading="saving" @click="saveConfig">保存并立即生效</el-button>
        </div>
      </div>

      <el-alert
        v-if="testResult"
        :type="testResult.ok ? 'success' : 'warning'"
        :title="`连通性检测 (${testResult.provider})：${testResult.message}`"
        show-icon
        style="margin-bottom: 18px; border-radius: 14px"
      />

      <el-form :model="form" label-width="148px" style="max-width: 740px">
        <el-form-item label="推理通道模式">
          <el-radio-group v-model="form.llmProvider">
            <el-radio-button value="openai_compat">云端 OpenAI 兼容 API</el-radio-button>
            <el-radio-button value="ollama">本地 Ollama 私有化</el-radio-button>
            <el-radio-button value="local_extractive">离线原文溯源模式</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <template v-if="form.llmProvider === 'openai_compat'">
          <el-form-item label="快捷厂商预设">
            <div class="preset-row">
              <el-button size="small" class="btn-butter" @click="applyPreset('deepseek')">DeepSeek</el-button>
              <el-button size="small" @click="applyPreset('qwen')">通义千问 (DashScope)</el-button>
              <el-button size="small" @click="applyPreset('gemini')">Gemini OpenAI 兼容</el-button>
            </div>
          </el-form-item>
          <el-form-item label="API Base URL">
            <el-input v-model="form.llmBaseUrl" placeholder="https://api.deepseek.com/v1" />
          </el-form-item>
          <el-form-item label="模型名称 (Model)">
            <el-input v-model="form.llmModel" placeholder="deepseek-chat" />
          </el-form-item>
          <el-form-item label="API Key">
            <el-input
              v-model="form.llmApiKey"
              type="password"
              show-password
              :placeholder="maskedKey ? `已配置 (${maskedKey})，留空保持不变` : '填入 API Key（仅保存在本地 .env，不落 Git）'"
            />
          </el-form-item>
        </template>

        <template v-if="form.llmProvider === 'ollama'">
          <el-form-item label="Ollama 服务地址">
            <el-input v-model="form.ollamaBaseUrl" placeholder="http://127.0.0.1:11434" />
          </el-form-item>
          <el-form-item label="本地模型名称">
            <el-input v-model="form.ollamaModel" placeholder="qwen2.5:7b" />
          </el-form-item>
        </template>

        <el-divider border-style="dashed" />

        <el-form-item label="默认思考深度档位">
          <el-radio-group v-model="form.defaultThinkingLevel">
            <el-radio-button value="off">关闭（极速 1x）</el-radio-button>
            <el-radio-button value="low">低（轻量 1.5x）</el-radio-button>
            <el-radio-button value="medium">中（均衡 2.5x）</el-radio-button>
            <el-radio-button value="high">高（深度 4x）</el-radio-button>
          </el-radio-group>
          <div class="field-hint">
            对应 DeepSeek 思考推理预算（<code class="md-code">reasoning_effort</code> + <code class="md-code">max_tokens</code> + 检索切片数）：关闭 900 tok / 低 1400 tok / 中 2600 tok / 高 4096 tok。问答页仍可按单次提问自由切换。
          </div>
        </el-form-item>

        <el-form-item label="合规拒答置信度阈值">
          <div class="slider-row">
            <el-slider v-model="form.refusalThreshold" :min="0.15" :max="0.75" :step="0.01" style="flex: 1" />
            <span class="threshold-pill mono num">{{ (form.refusalThreshold * 100).toFixed(0) }}%</span>
          </div>
          <div class="field-hint">
            推荐值 <strong>45%</strong>：低于该置信度的查询将被强制拒答，防止跨密级越权或库外问题诱发大模型幻觉。
          </div>
        </el-form-item>
      </el-form>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { settingsApi } from '@/api/client'

const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const maskedKey = ref('')
const testResult = ref<any>(null)

const form = ref({
  llmProvider: 'openai_compat',
  llmBaseUrl: 'https://api.deepseek.com/v1',
  llmModel: 'deepseek-chat',
  llmApiKey: '',
  ollamaBaseUrl: 'http://127.0.0.1:11434',
  ollamaModel: 'qwen2.5:7b',
  refusalThreshold: 0.45,
  defaultThinkingLevel: 'medium'
})

function applyPreset(vendor: 'deepseek' | 'qwen' | 'gemini') {
  if (vendor === 'deepseek') {
    form.value.llmBaseUrl = 'https://api.deepseek.com/v1'
    form.value.llmModel = 'deepseek-chat'
  } else if (vendor === 'qwen') {
    form.value.llmBaseUrl = 'https://dashscope.aliyuncs.com/compatible-mode/v1'
    form.value.llmModel = 'qwen-plus'
  } else {
    form.value.llmBaseUrl = 'https://generativelanguage.googleapis.com/v1beta/openai'
    form.value.llmModel = 'gemini-2.5-flash'
  }
}

async function loadConfig() {
  loading.value = true
  try {
    const cfg = await settingsApi.getAi()
    form.value.llmProvider = cfg.llmProvider
    form.value.llmBaseUrl = cfg.llmBaseUrl
    form.value.llmModel = cfg.llmModel
    form.value.ollamaBaseUrl = cfg.ollamaBaseUrl
    form.value.ollamaModel = cfg.ollamaModel
    form.value.refusalThreshold = cfg.refusalThreshold
    form.value.defaultThinkingLevel = cfg.defaultThinkingLevel || 'medium'
    maskedKey.value = cfg.llmApiKeyMasked || ''
    form.value.llmApiKey = ''
  } finally {
    loading.value = false
  }
}

async function saveConfig() {
  saving.value = true
  try {
    const payload: Record<string, any> = {
      llmProvider: form.value.llmProvider,
      llmBaseUrl: form.value.llmBaseUrl,
      llmModel: form.value.llmModel,
      ollamaBaseUrl: form.value.ollamaBaseUrl,
      ollamaModel: form.value.ollamaModel,
      refusalThreshold: form.value.refusalThreshold,
      defaultThinkingLevel: form.value.defaultThinkingLevel
    }
    if (form.value.llmApiKey.trim()) {
      payload.llmApiKey = form.value.llmApiKey.trim()
    }
    const updated = await settingsApi.updateAi(payload)
    maskedKey.value = updated.llmApiKeyMasked || ''
    form.value.llmApiKey = ''
    ElMessage.success('模型与合规策略已热更新并立即生效')
  } finally {
    saving.value = false
  }
}

async function testConnection() {
  testing.value = true
  try {
    testResult.value = await settingsApi.testAi()
  } finally {
    testing.value = false
  }
}

onMounted(loadConfig)
</script>

<style scoped>
.cfg-card {
  padding: 22px 26px;
}

.cfg-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  padding-bottom: 18px;
  margin-bottom: 20px;
  border-bottom: 1.5px dashed var(--border-caramel);
  flex-wrap: wrap;
}

.cfg-head h3 {
  margin: 0 0 6px;
  font-size: 16.5px;
  font-weight: 800;
}

.cfg-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ink-muted);
}

.head-btns {
  display: flex;
  gap: 10px;
}

.preset-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.slider-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 16px;
}

.threshold-pill {
  min-width: 56px;
  text-align: center;
  font-weight: 800;
  font-size: 13px;
  color: var(--coral);
  background: var(--coral-tint);
  border: 1.5px solid var(--coral-border);
  border-radius: var(--radius-pill);
  padding: 4px 10px;
}

.field-hint {
  font-size: 12px;
  color: var(--ink-muted);
  margin-top: 6px;
  line-height: 1.65;
}
</style>
