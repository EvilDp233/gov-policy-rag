<template>
  <div class="gov-card page-card">
    <div class="toolbar">
      <div class="filters">
        <el-input v-model="keyword" placeholder="搜索制度名称或编号" clearable style="width: 240px" @keyup.enter="loadDocs" />
        <el-select v-model="statusFilter" placeholder="状态" clearable style="width: 120px" @change="loadDocs">
          <el-option label="生效中" value="ACTIVE" />
          <el-option label="已停用" value="INACTIVE" />
        </el-select>
        <el-button class="btn-butter" @click="loadDocs">查询</el-button>
      </div>

      <div class="actions">
        <el-button v-if="auth.isAdmin" @click="handleSyncAll" :loading="syncing">同步全量索引</el-button>
        <el-button v-if="auth.canUpload" type="primary" @click="uploadVisible = true">+ 新增 / 上传制度</el-button>
      </div>
    </div>

    <div class="scope-banner">
      <svg class="ui-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
      <span>
        <strong>权限隔离保护中：</strong>当前账号（{{ auth.user?.displayName }} · {{ auth.user?.clearanceLabel }}）仅展示并允许检索有权限的制度文档；启用/停用将自动刷新权限隔离缓存。
      </span>
    </div>

    <el-table :data="docs" v-loading="loading" stripe border>
      <el-table-column prop="docCode" label="制度编号" width="165">
        <template #default="{ row }">
          <span class="mono">{{ row.docCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="制度全称" min-width="240" />
      <el-table-column prop="departmentLabel" label="归属部门" width="130" />
      <el-table-column label="安全密级" width="145">
        <template #default="{ row }">
          <el-tag :class="`security-badge-${row.securityLevel}`" size="small" effect="plain">
            {{ row.securityLabel }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="chunkCount" label="切片数" width="85" align="center" />
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
            {{ row.status === 'ACTIVE' ? '生效中' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="effectiveDate" label="生效日期" width="115">
        <template #default="{ row }">
          <span class="mono">{{ row.effectiveDate || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="270" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openFullReader(row)">全文阅读</el-button>
          <el-button link type="primary" size="small" @click="openChunks(row)">切片预览</el-button>
          <el-button
            v-if="auth.canUpload"
            link
            :type="row.status === 'ACTIVE' ? 'warning' : 'success'"
            size="small"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
          </el-button>
          <el-popconfirm v-if="auth.isAdmin" title="确认删除该制度并清除全部切片索引？" @confirm="removeDoc(row.id)">
            <template #reference>
              <el-button link type="danger" size="small">删除</el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="uploadVisible" title="新增 / 上传制度文档" width="600px">
      <el-form :model="form" label-width="96px">
        <el-form-item label="制度编号" required>
          <el-input v-model="form.docCode" placeholder="例如 GOV-IT-2026-05" />
        </el-form-item>
        <el-form-item label="制度标题" required>
          <el-input v-model="form.title" placeholder="例如 研发代码安全与上线变更管理办法" />
        </el-form-item>
        <el-form-item label="归属部门" required>
          <el-select v-model="form.department" style="width: 100%">
            <el-option label="全员通用 (ALL)" value="ALL" />
            <el-option label="研发部 (RD)" value="RD" />
            <el-option label="采购与招投标部 (PROCUREMENT)" value="PROCUREMENT" />
            <el-option label="财务风控部 (FINANCE)" value="FINANCE" />
            <el-option label="信息安全部 (INFOSEC)" value="INFOSEC" />
          </el-select>
        </el-form-item>
        <el-form-item label="安全密级" required>
          <el-select v-model="form.securityLevel" style="width: 100%">
            <el-option label="公开 (PUBLIC)" :value="1" />
            <el-option label="内部 (INTERNAL)" :value="2" />
            <el-option label="机密 (CONFIDENTIAL)" :value="3" :disabled="!auth.isAdmin" />
          </el-select>
        </el-form-item>
        <el-form-item label="生效日期">
          <el-input v-model="form.effectiveDate" placeholder="2026-04-01" />
        </el-form-item>
        <el-form-item label="上传文件">
          <input type="file" accept=".md,.txt,.pdf,.docx" @change="onFileChange" />
          <div class="file-tip">支持 .md / .txt / .pdf / .docx；也可直接在下方粘贴条款正文</div>
        </el-form-item>
        <el-form-item label="正文文本">
          <el-input v-model="form.contentText" type="textarea" :rows="6" placeholder="第一条 ..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitUpload">保存并建索引</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="fullReaderVisible" title="授权制度全文手册" size="50%">
      <div v-if="fullReaderDoc" class="reader-sheet">
        <div class="reader-head">
          <span class="reader-code mono">{{ fullReaderDoc.docCode }}</span>
          <h2 class="reader-title">{{ fullReaderDoc.title }}</h2>
        </div>
        <div class="reader-body">{{ fullReaderDoc.contentText }}</div>
      </div>
    </el-drawer>

    <el-drawer v-model="chunkDrawerVisible" :title="`条款切片预览 · ${currentDocTitle}`" size="48%">
      <div v-if="chunksLoading" style="padding: 20px; color: var(--ink-muted)">加载中...</div>
      <div v-else class="chunk-list">
        <div v-for="c in chunks" :key="c.chunkId" class="chunk-item">
          <div class="chunk-meta">
            <el-tag size="small">{{ c.articleNo || '#' + c.chunkIndex }}</el-tag>
            <span class="chunk-chap">{{ c.chapter }}</span>
            <span class="chunk-id mono">{{ c.chunkId }}</span>
          </div>
          <div class="chunk-body">{{ c.content }}</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { docApi } from '@/api/client'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const syncing = ref(false)
const docs = ref<any[]>([])
const keyword = ref('')
const statusFilter = ref('')

const uploadVisible = ref(false)
const submitting = ref(false)
const selectedFile = ref<File | null>(null)
const form = ref({
  docCode: '',
  title: '',
  department: auth.isAdmin ? 'ALL' : (auth.user?.department || 'ALL'),
  securityLevel: 1,
  effectiveDate: '2026-04-01',
  contentText: ''
})

const chunkDrawerVisible = ref(false)
const chunksLoading = ref(false)
const currentDocTitle = ref('')
const chunks = ref<any[]>([])
const fullReaderVisible = ref(false)
const fullReaderDoc = ref<any>(null)

async function openFullReader(row: any) {
  fullReaderVisible.value = true
  fullReaderDoc.value = await docApi.detail(row.id)
}

async function loadDocs() {
  loading.value = true
  try {
    docs.value = await docApi.list({
      keyword: keyword.value || undefined,
      status: statusFilter.value || undefined
    })
  } finally {
    loading.value = false
  }
}

function onFileChange(e: Event) {
  const target = e.target as HTMLInputElement
  selectedFile.value = target.files?.[0] || null
}

async function submitUpload() {
  if (!form.value.docCode || !form.value.title) {
    ElMessage.warning('请填写制度编号和标题')
    return
  }
  const fd = new FormData()
  fd.append('docCode', form.value.docCode)
  fd.append('title', form.value.title)
  fd.append('department', form.value.department)
  fd.append('securityLevel', String(form.value.securityLevel))
  fd.append('effectiveDate', form.value.effectiveDate)
  if (form.value.contentText) fd.append('contentText', form.value.contentText)
  if (selectedFile.value) fd.append('file', selectedFile.value)

  submitting.value = true
  try {
    await docApi.upload(fd)
    ElMessage.success('制度已入库并完成条款级索引构建')
    uploadVisible.value = false
    form.value.docCode = ''
    form.value.title = ''
    form.value.contentText = ''
    selectedFile.value = null
    await loadDocs()
  } finally {
    submitting.value = false
  }
}

async function openChunks(row: any) {
  currentDocTitle.value = row.title
  chunkDrawerVisible.value = true
  chunksLoading.value = true
  try {
    chunks.value = await docApi.chunks(row.id)
  } finally {
    chunksLoading.value = false
  }
}

async function toggleStatus(row: any) {
  const nextStatus = row.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  await docApi.updateStatus(row.id, nextStatus)
  ElMessage.success(`制度已切换为：${nextStatus === 'ACTIVE' ? '生效中' : '已停用'}`)
  await loadDocs()
}

async function removeDoc(id: number) {
  await docApi.remove(id)
  ElMessage.success('已删除制度及对应索引切片')
  await loadDocs()
}

async function handleSyncAll() {
  syncing.value = true
  try {
    const res = await docApi.syncAll()
    ElMessage.success(`同步完成：共 ${res.total} 份，成功 ${res.synced} 份`)
    await loadDocs()
  } finally {
    syncing.value = false
  }
}

onMounted(loadDocs)
</script>

<style scoped>
.page-card {
  padding: 20px 22px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
  flex-wrap: wrap;
  gap: 10px;
}

.filters,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.scope-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 16px;
  margin-bottom: 16px;
  background: var(--mint-tint);
  border: 1.5px solid var(--mint-border);
  border-radius: 16px;
  color: var(--mint);
  font-size: 13px;
}

.file-tip {
  font-size: 12px;
  color: var(--ink-muted);
  margin-top: 4px;
}

.reader-sheet {
  padding: 4px 6px 24px;
}

.reader-head {
  text-align: center;
  background: var(--bg-warm);
  border: 1.5px solid var(--border-caramel);
  border-radius: 18px;
  padding: 16px;
  margin-bottom: 16px;
}

.reader-code {
  display: inline-block;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--coral);
  background: var(--coral-tint);
  border: 1px solid var(--coral-border);
  padding: 2px 10px;
  border-radius: var(--radius-pill);
  margin-bottom: 6px;
}

.reader-title {
  font-size: 19px;
  font-weight: 800;
  margin: 0;
}

.reader-body {
  white-space: pre-wrap;
  line-height: 1.9;
  font-size: 14px;
  color: var(--ink-primary);
  background: var(--bg-surface);
  border: 1.5px solid var(--border-caramel);
  border-radius: 18px;
  padding: 18px 22px;
}

.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chunk-item {
  border: 1.5px solid var(--border-caramel);
  border-radius: 16px;
  padding: 13px 15px;
  background: var(--bg-warm);
}

.chunk-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12px;
}

.chunk-chap {
  color: var(--ink-primary);
  font-weight: 700;
}

.chunk-id {
  margin-left: auto;
  color: var(--ink-muted);
}

.chunk-body {
  font-size: 13px;
  line-height: 1.72;
  color: var(--ink-secondary);
  white-space: pre-wrap;
}
</style>
