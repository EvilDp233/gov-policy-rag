<template>
  <div class="rbac-page" v-loading="loading">
    <!-- 实时「用户 × 制度」三维访问权限矩阵 -->
    <div class="gov-card section-card">
      <div class="sec-head">
        <div>
          <h3>RBAC 三维访问权限矩阵（用户 × 制度文档）</h3>
          <p class="sec-sub">
            下沉判定公式：<code class="md-code">ACTIVE &amp;&amp; doc.securityLevel &lt;= user.clearanceLevel &amp;&amp; (ADMIN || doc.dept == ALL || doc.dept == user.dept)</code>
          </p>
        </div>
        <el-button type="primary" @click="createVisible = true">新增用户账号</el-button>
      </div>

      <el-table :data="matrixRows" border stripe size="small">
        <el-table-column prop="username" label="账号" width="120" fixed>
          <template #default="{ row }">
            <span class="mono">{{ row.username }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="displayName" label="姓名" width="150" fixed />
        <el-table-column label="角色 / 部门 / 密级" width="248" fixed>
          <template #default="{ row }">
            <div class="perm-inline">
              <el-tag size="small" effect="plain">{{ row.role }}</el-tag>
              <el-tag size="small" type="info" effect="plain">{{ row.departmentLabel }}</el-tag>
              <el-tag :class="`security-badge-${row.clearanceLevel}`" size="small" effect="plain">{{ row.clearanceCode }}</el-tag>
            </div>
          </template>
        </el-table-column>

        <el-table-column
          v-for="doc in matrixDocs"
          :key="doc.id"
          :label="`${doc.docCode} (${doc.securityCode})`"
          min-width="186"
          align="center"
        >
          <template #header>
            <div class="col-doc-head">
              <div class="mono">{{ doc.docCode }}</div>
              <div class="col-doc-sub">{{ short(doc.title) }} · {{ doc.departmentLabel }}</div>
            </div>
          </template>
          <template #default="{ row }">
            <span v-if="row.access?.[String(doc.id)]?.allowed" class="perm-cell perm-allow">
              <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
              允许检索
            </span>
            <span v-else class="perm-cell perm-deny">
              <svg class="ui-ico-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
              {{ row.access?.[String(doc.id)]?.reason || '拒绝' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="动态调整" width="105" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">调整权限</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 新增用户弹窗 -->
    <el-dialog v-model="createVisible" title="新增系统用户（自定义角色与密级）" width="460px">
      <el-form :model="createForm" label-width="90px">
        <el-form-item label="登录账号" required>
          <el-input v-model="createForm.username" placeholder="例如 sec_wang" />
        </el-form-item>
        <el-form-item label="用户姓名" required>
          <el-input v-model="createForm.displayName" placeholder="例如 王敏（信息安全专员）" />
        </el-form-item>
        <el-form-item label="初始密码">
          <el-input v-model="createForm.password" placeholder="留空默认 GovRag@2026" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="createForm.role" style="width: 100%">
            <el-option label="普通员工 (EMPLOYEE)" value="EMPLOYEE" />
            <el-option label="部门经理 (MANAGER)" value="MANAGER" />
            <el-option label="系统管理员 (ADMIN)" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属部门">
          <el-select v-model="createForm.department" style="width: 100%">
            <el-option label="研发部 (RD)" value="RD" />
            <el-option label="采购与招投标部 (PROCUREMENT)" value="PROCUREMENT" />
            <el-option label="财务风控部 (FINANCE)" value="FINANCE" />
            <el-option label="信息安全部 (INFOSEC)" value="INFOSEC" />
          </el-select>
        </el-form-item>
        <el-form-item label="密级权限">
          <el-select v-model="createForm.clearanceLevel" style="width: 100%">
            <el-option label="公开 (PUBLIC - 1)" :value="1" />
            <el-option label="内部 (INTERNAL - 2)" :value="2" />
            <el-option label="机密 (CONFIDENTIAL - 3)" :value="3" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreate">创建账号</el-button>
      </template>
    </el-dialog>

    <!-- 调整用户权限弹窗 -->
    <el-dialog v-model="editVisible" :title="`动态调整权限 · ${editForm.username}`" width="440px">
      <el-form :model="editForm" label-width="90px">
        <el-form-item label="角色">
          <el-select v-model="editForm.role" style="width: 100%">
            <el-option label="普通员工 (EMPLOYEE)" value="EMPLOYEE" />
            <el-option label="部门经理 (MANAGER)" value="MANAGER" />
            <el-option label="系统管理员 (ADMIN)" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属部门">
          <el-select v-model="editForm.department" style="width: 100%">
            <el-option label="研发部 (RD)" value="RD" />
            <el-option label="采购与招投标部 (PROCUREMENT)" value="PROCUREMENT" />
            <el-option label="财务风控部 (FINANCE)" value="FINANCE" />
            <el-option label="信息安全部 (INFOSEC)" value="INFOSEC" />
          </el-select>
        </el-form-item>
        <el-form-item label="密级权限">
          <el-select v-model="editForm.clearanceLevel" style="width: 100%">
            <el-option label="公开 (PUBLIC - 1)" :value="1" />
            <el-option label="内部 (INTERNAL - 2)" :value="2" />
            <el-option label="机密 (CONFIDENTIAL - 3)" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="账号状态">
          <el-switch v-model="editForm.enabled" active-text="启用" inactive-text="禁用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="submitEdit">保存并刷新矩阵</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { userAdminApi } from '@/api/client'

const loading = ref(false)
const matrixDocs = ref<any[]>([])
const matrixRows = ref<any[]>([])

const createVisible = ref(false)
const createForm = ref({
  username: '',
  displayName: '',
  password: '',
  role: 'EMPLOYEE',
  department: 'RD',
  clearanceLevel: 1
})

const editVisible = ref(false)
const editForm = ref<any>({ id: 0, username: '', role: 'EMPLOYEE', department: 'RD', clearanceLevel: 1, enabled: true })

function short(s: string) {
  return s.length > 10 ? s.slice(0, 10) + '…' : s
}

async function loadMatrix() {
  loading.value = true
  try {
    const res = await userAdminApi.matrix()
    matrixDocs.value = res.documents || []
    matrixRows.value = res.matrix || []
  } finally {
    loading.value = false
  }
}

async function submitCreate() {
  if (!createForm.value.username || !createForm.value.displayName) {
    ElMessage.warning('请填写登录账号和姓名')
    return
  }
  await userAdminApi.create(createForm.value)
  ElMessage.success('新用户已创建并实时纳入权限矩阵')
  createVisible.value = false
  createForm.value = { username: '', displayName: '', password: '', role: 'EMPLOYEE', department: 'RD', clearanceLevel: 1 }
  await loadMatrix()
}

function openEdit(row: any) {
  editForm.value = {
    id: row.id,
    username: row.username,
    role: row.role,
    department: row.department,
    clearanceLevel: row.clearanceLevel,
    enabled: row.enabled
  }
  editVisible.value = true
}

async function submitEdit() {
  await userAdminApi.update(editForm.value.id, editForm.value)
  ElMessage.success('用户权限已更新（重新登录该账号即生效）')
  editVisible.value = false
  await loadMatrix()
}

onMounted(loadMatrix)
</script>

<style scoped>
.rbac-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.section-card {
  padding: 20px 22px;
}

.sec-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  gap: 16px;
  flex-wrap: wrap;
}

.sec-head h3 {
  margin: 0 0 6px;
  font-size: 16px;
  color: var(--ink-primary);
}

.sec-sub {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-muted);
}

.perm-inline {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.col-doc-head {
  line-height: 1.4;
}

.col-doc-sub {
  font-size: 11px;
  font-weight: 400;
  color: var(--ink-muted);
}

.perm-cell {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11.5px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: var(--radius-xs);
  border: 1px solid;
}

.perm-allow {
  background: var(--jade-tint);
  border-color: var(--jade-border);
  color: var(--jade);
}

.perm-deny {
  background: var(--cinnabar-tint);
  border-color: var(--cinnabar-border);
  color: var(--cinnabar);
}
</style>
