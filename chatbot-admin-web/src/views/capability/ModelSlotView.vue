<template>
  <div class="model-slot-page">
    <el-alert
        v-if="completeness && !completeness.complete"
        type="warning"
        show-icon
        :closable="false"
        :title="`完整性提示：未绑定槽位 [${completeness.unboundSlots.join(', ') || '无'}]，缺凭证供应商 [${completeness.providersMissingCredentials.join(', ') || '无'}]`"
        style="margin-bottom: 16px"
    />

    <el-card v-if="activeReembedJob" shadow="never" style="margin-bottom: 16px">
      <template #header>当前重嵌入迁移任务 #{{ activeReembedJob.id }} ({{ activeReembedJob.status }})</template>
      <el-progress
          :percentage="
          activeReembedJob.totalCount > 0
            ? Math.round((activeReembedJob.processedCount / activeReembedJob.totalCount) * 100)
            : activeReembedJob.status === 'completed'
              ? 100
              : 0
        "
          :status="activeReembedJob.status === 'failed' ? 'exception' : activeReembedJob.status === 'completed' ? 'success' : undefined"
      />
      <div class="reembed-meta">
        已处理 {{ activeReembedJob.processedCount }} / {{ activeReembedJob.totalCount }}（失败
        {{ activeReembedJob.failedCount }}）
      </div>
    </el-card>

    <el-card shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="九槽位绑定" name="slots">
          <el-table :data="slots" border stripe>
            <el-table-column prop="slotCode" label="槽位代号" width="160"/>
            <el-table-column prop="providerCode" label="供应商" width="140">
              <template #default="{ row }">{{ row.providerCode || '未绑定' }}</template>
            </el-table-column>
            <el-table-column prop="modelId" label="模型 ID" min-width="180">
              <template #default="{ row }">{{ row.modelId || '-' }}</template>
            </el-table-column>
            <el-table-column prop="genParamsJson" label="生成参数" min-width="200" show-overflow-tooltip/>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
                  {{ row.enabled ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120">
              <template #default="{ row }">
                <el-button link type="primary" @click="openSlotEdit(row)">配置绑定</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="供应商" name="providers">
          <div class="tab-toolbar">
            <el-button type="primary" size="small" @click="openProviderEdit()">新增供应商</el-button>
          </div>
          <el-table :data="providers" border stripe>
            <el-table-column prop="code" label="Code" width="130"/>
            <el-table-column prop="displayName" label="名称" width="160"/>
            <el-table-column prop="dialect" label="协议方言" width="130"/>
            <el-table-column prop="baseUrl" label="Base URL" min-width="220" show-overflow-tooltip/>
            <el-table-column prop="availableCredentialCount" label="可用凭证数" width="110"/>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{
                    row.enabled ? '启用' : '停用'
                  }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100">
              <template #default="{ row }">
                <el-button link type="primary" @click="openProviderEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="模型清单" name="models">
          <div class="tab-toolbar">
            <el-button type="primary" size="small" @click="openModelEdit()">新增模型</el-button>
          </div>
          <el-table :data="models" border stripe>
            <el-table-column prop="providerCode" label="供应商" width="120"/>
            <el-table-column prop="modelId" label="模型 ID" width="180"/>
            <el-table-column prop="displayName" label="展示名" width="160"/>
            <el-table-column label="能力声明" min-width="220">
              <template #default="{ row }">
                <div class="cap-summary">
                  <el-tag v-if="parseCap(row.capabilityJson).vision" size="small" type="success">视觉识图</el-tag>
                  <el-tag v-if="parseCap(row.capabilityJson).toolUse" size="small" type="primary">工具调用</el-tag>
                  <span class="meta-text">
                    上下文 {{
                      formatK(parseCap(row.capabilityJson).contextWindow)
                    }} / 输出 {{ formatK(parseCap(row.capabilityJson).maxOutputTokens) }}
                    <template v-if="parseCap(row.capabilityJson).dimension"> / 维度 {{
                        parseCap(row.capabilityJson).dimension
                      }}</template>
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="单价（元/百万Token）" min-width="200">
              <template #default="{ row }">
                <span class="meta-text">{{ formatPriceSummary(row.priceJson) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100">
              <template #default="{ row }">
                <el-button link type="primary" @click="openModelEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="凭证池" name="credentials">
          <div class="tab-toolbar">
            <el-button type="primary" size="small" @click="credDialog = true">新增凭证</el-button>
          </div>
          <el-table :data="credentials" border stripe>
            <el-table-column label="归属类型" width="160">
              <template #header>
                <span>归属类型</span>
                <el-tooltip content="标识该密钥的用途：模型供应商 API、HTTP 泛化工具鉴权、或聊天平台接入" placement="top">
                  <el-icon class="help-icon">
                    <QuestionFilled/>
                  </el-icon>
                </el-tooltip>
              </template>
              <template #default="{ row }">
                <el-tag size="small"
                        :type="row.ownerKind === 'provider' ? 'primary' : row.ownerKind === 'http_tool' ? 'warning' : 'info'">
                  {{ ownerKindLabel(row.ownerKind) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="ownerCode" label="归属标识" width="160"/>
            <el-table-column prop="keyMask" label="脱敏密钥" width="180">
              <template #default="{ row }"><code>{{ row.keyMask }}</code></template>
            </el-table-column>
            <el-table-column label="状态" width="140">
              <template #default="{ row }">
                <el-tag
                    :type="row.status === 'available' ? 'success' : row.status === 'cooldown' ? 'warning' : 'danger'"
                    size="small">
                  {{ credStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="cooldownUntil" label="冷却截止" width="180"/>
            <el-table-column label="操作" width="160">
              <template #default="{ row }">
                <el-button
                    link
                    type="primary"
                    @click="toggleCred(row)"
                >
                  {{ row.status === 'disabled' ? '启用' : '停用' }}
                </el-button>
                <el-button
                    link
                    type="danger"
                    :disabled="row.status !== 'disabled'"
                    @click="removeCred(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 槽位编辑弹窗 -->
    <el-dialog v-model="slotDialog" :title="`配置槽位：${slotForm.slotCode}`" width="500px">
      <el-form :model="slotForm" label-width="100px">
        <el-form-item label="供应商">
          <el-select v-model="slotForm.providerCode" style="width: 100%">
            <el-option v-for="p in providers" :key="p.code" :label="p.displayName" :value="p.code"/>
          </el-select>
        </el-form-item>
        <el-form-item label="模型">
          <el-select v-model="slotForm.modelId" style="width: 100%">
            <el-option
                v-for="m in models.filter((x) => x.providerCode === slotForm.providerCode)"
                :key="m.modelId"
                :label="m.displayName || m.modelId"
                :value="m.modelId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="生成参数">
          <el-input v-model="slotForm.genParamsJson" type="textarea" :rows="3"/>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="slotForm.enabled"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="slotDialog = false">取消</el-button>
        <el-button type="primary" @click="saveSlot">保存</el-button>
      </template>
    </el-dialog>

    <!-- 供应商弹窗 -->
    <el-dialog v-model="providerDialog" :title="providerForm.id ? '编辑供应商' : '新增供应商'" width="500px">
      <el-form :model="providerForm" label-width="100px">
        <el-form-item label="Code">
          <el-input v-model="providerForm.code" :disabled="Boolean(providerForm.id)"/>
        </el-form-item>
        <el-form-item label="展示名">
          <el-input v-model="providerForm.displayName"/>
        </el-form-item>
        <el-form-item label="方言">
          <el-select v-model="providerForm.dialect" style="width: 100%">
            <el-option label="openai-compat" value="openai-compat"/>
            <el-option label="gemini" value="gemini"/>
          </el-select>
        </el-form-item>
        <el-form-item label="Base URL">
          <el-input v-model="providerForm.baseUrl"/>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="providerForm.enabled"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="providerDialog = false">取消</el-button>
        <el-button type="primary" @click="saveProvider">保存</el-button>
      </template>
    </el-dialog>

    <!-- 模型弹窗 -->
    <el-dialog v-model="modelDialog" :title="modelForm.id ? '编辑模型' : '新增模型'" width="580px">
      <el-form :model="modelForm" label-width="120px">
        <el-form-item label="供应商" required>
          <el-select
              v-model="modelForm.providerCode"
              :disabled="Boolean(modelForm.id)"
              filterable
              allow-create
              placeholder="选择已配置的供应商"
              style="width: 100%"
          >
            <el-option
                v-for="p in providers"
                :key="p.code"
                :label="`${p.displayName} (${p.code})`"
                :value="p.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="模型 ID" required>
          <el-input v-model="modelForm.modelId" :disabled="Boolean(modelForm.id)"
                    placeholder="如：gpt-4o / deepseek-chat"/>
        </el-form-item>
        <el-form-item label="展示名">
          <el-input v-model="modelForm.displayName" placeholder="便于后台识别的名称，如：GPT-4o"/>
        </el-form-item>

        <el-divider content-position="left">模型能力配置</el-divider>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="支持视觉识图">
              <el-switch v-model="capForm.vision"/>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="支持工具调用">
              <el-switch v-model="capForm.toolUse"/>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="上下文窗口">
              <el-input-number v-model="capForm.contextWindow" :min="1024" :step="4096" style="width: 100%"/>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="最大输出 Token">
              <el-input-number v-model="capForm.maxOutputTokens" :min="256" :step="1024" style="width: 100%"/>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="向量维度">
          <el-input-number v-model="capForm.dimension" :min="0" :step="256" placeholder="仅 Embedding 模型填写"
                           style="width: 200px"/>
          <span class="field-hint">仅向量嵌入（Embedding）模型需要填写，如 1536；对话模型填 0 即可</span>
        </el-form-item>

        <el-divider content-position="left">单价配置（单位：元 / 百万 Token，可选）</el-divider>
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="输入单价" label-width="76px">
              <el-input-number v-model="priceForm.inputPerMillion" :min="0" :precision="4" :step="0.5"
                               controls-position="right" style="width: 100%"/>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="输出单价" label-width="76px">
              <el-input-number v-model="priceForm.outputPerMillion" :min="0" :precision="4" :step="0.5"
                               controls-position="right" style="width: 100%"/>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="缓存单价" label-width="76px">
              <el-input-number v-model="priceForm.cachedPerMillion" :min="0" :precision="4" :step="0.1"
                               controls-position="right" style="width: 100%"/>
            </el-form-item>
          </el-col>
        </el-row>
        <div class="field-hint" style="margin: -6px 0 12px 120px">
          用于统计每日模型花费与成本熔断核算，留 0 或不填不影响模型正常调用
        </div>

        <el-form-item label="启用">
          <el-switch v-model="modelForm.enabled"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="modelDialog = false">取消</el-button>
        <el-button type="primary" @click="saveModel">保存</el-button>
      </template>
    </el-dialog>

    <!-- 凭证弹窗 -->
    <el-dialog v-model="credDialog" title="新增凭证（密文落库）" width="500px">
      <el-form :model="credForm" label-width="100px">
        <el-form-item label="归属类型">
          <el-select v-model="credForm.ownerKind" style="width: 100%" @change="credForm.ownerCode = ''">
            <el-option label="模型供应商（调用大模型 API Key）" value="provider"/>
            <el-option label="HTTP 泛化工具（外部接口鉴权密钥）" value="http_tool"/>
            <el-option label="聊天平台 / Bot（平台接入 Token）" value="platform"/>
          </el-select>
          <div class="field-hint">选择这条密钥用于哪里：大模型供应商、自定义 HTTP 工具，还是聊天平台接入</div>
        </el-form-item>
        <el-form-item label="归属标识">
          <el-select
              v-if="credForm.ownerKind === 'provider'"
              v-model="credForm.ownerCode"
              filterable
              allow-create
              placeholder="选择或输入供应商 Code（如 openai、deepseek）"
              style="width: 100%"
          >
            <el-option
                v-for="p in providers"
                :key="p.code"
                :label="`${p.displayName} (${p.code})`"
                :value="p.code"
            />
          </el-select>
          <el-input
              v-else
              v-model="credForm.ownerCode"
              :placeholder="credForm.ownerKind === 'http_tool' ? '填写 HTTP 工具名称（如 weather_api）' : '填写平台或 Bot 标识'"
          />
        </el-form-item>
        <el-form-item label="明文密钥">
          <el-input v-model="credForm.secretPlain" type="password" show-password
                    placeholder="输入 API Key 或 Token，保存后将加密存储"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="credDialog = false">取消</el-button>
        <el-button type="primary" @click="saveCred">保存</el-button>
      </template>
    </el-dialog>

    <!-- Embedding 维度冲突阻断 + 确认发起重嵌入 -->
    <HighRiskConfirmDialog
        v-model:visible="reembedConfirm.visible"
        title="Embedding 模型维度冲突，需要全量重嵌入迁移"
        warning-text="直接切换不同维度的 Embedding 模型会导致 Qdrant 向量检索失败。确认后将异步创建新集合并全量重嵌入活跃记忆。"
        :impact-items="reembedImpact"
        confirm-button-text="确认发起重嵌入迁移"
        @confirm="confirmStartReembed"
    />
  </div>
</template>

<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {ElMessage} from 'element-plus'
import {QuestionFilled} from '@element-plus/icons-vue'
import {ApiError} from '@/api/http'
import HighRiskConfirmDialog from '@/components/HighRiskConfirmDialog.vue'
import {
  type CompletenessView,
  type CredentialItem,
  llmApi,
  type ModelItem,
  type ProviderItem,
  type ReembedJobItem,
  type SlotItem,
} from '@/api/capability'

const activeTab = ref('slots')
const completeness = ref<CompletenessView | null>(null)
const providers = ref<ProviderItem[]>([])
const models = ref<ModelItem[]>([])
const slots = ref<SlotItem[]>([])
const credentials = ref<CredentialItem[]>([])
const activeReembedJob = ref<ReembedJobItem | null>(null)

const slotDialog = ref(false)
const slotForm = reactive({slotCode: '', providerCode: '', modelId: '', genParamsJson: '{}', enabled: true})

const providerDialog = ref(false)
const providerForm = reactive({id: 0, code: '', displayName: '', dialect: 'openai', baseUrl: '', enabled: true})

const modelDialog = ref(false)
const modelForm = reactive({
  id: 0,
  providerCode: '',
  modelId: '',
  displayName: '',
  capabilityJson: '{}',
  priceJson: '{}',
  enabled: true
})

const capForm = reactive({
  vision: false,
  toolUse: true,
  contextWindow: 128000,
  maxOutputTokens: 8192,
  dimension: 0,
})

const priceForm = reactive({
  inputPerMillion: 0,
  outputPerMillion: 0,
  cachedPerMillion: 0,
})

function parseCap(jsonStr?: string) {
  try {
    const obj = JSON.parse(jsonStr || '{}') || {}
    return {
      vision: Boolean(obj.vision),
      toolUse: Boolean(obj.toolUse),
      contextWindow: Number(obj.contextWindow) || 0,
      maxOutputTokens: Number(obj.maxOutputTokens) || 0,
      dimension: Number(obj.dimension) || 0,
    }
  } catch {
    return {vision: false, toolUse: false, contextWindow: 0, maxOutputTokens: 0, dimension: 0}
  }
}

function formatK(n: number) {
  if (!n) return '-'
  return n >= 1024 ? `${Math.round(n / 1024)}K` : String(n)
}

function formatPriceSummary(jsonStr?: string) {
  try {
    const obj = JSON.parse(jsonStr || '{}') || {}
    const parts: string[] = []
    if (obj.inputPerMillion != null) parts.push(`输入 ¥${obj.inputPerMillion}`)
    if (obj.outputPerMillion != null) parts.push(`输出 ¥${obj.outputPerMillion}`)
    if (obj.cachedPerMillion != null) parts.push(`缓存 ¥${obj.cachedPerMillion}`)
    return parts.length > 0 ? parts.join(' / ') : '未配置'
  } catch {
    return '未配置'
  }
}

function ownerKindLabel(kind: string) {
  const map: Record<string, string> = {
    provider: '模型供应商',
    http_tool: 'HTTP 工具',
    platform: '聊天平台',
  }
  return map[kind] || kind
}

function credStatusLabel(status: string) {
  const map: Record<string, string> = {
    available: '可用',
    cooldown: '冷却中',
    disabled: '已停用',
  }
  return map[status] || status
}

const credDialog = ref(false)
const credForm = reactive({ownerKind: 'provider', ownerCode: '', secretPlain: ''})

const reembedConfirm = reactive<{
  visible: boolean
  targetModelId: number
  currentDimension: number
  targetDimension: number
  affectedMemoryCount: number
}>({
  visible: false,
  targetModelId: 0,
  currentDimension: 0,
  targetDimension: 0,
  affectedMemoryCount: 0,
})

const reembedImpact = computed(() => [
  {label: '当前集合维度', value: reembedConfirm.currentDimension},
  {label: '目标模型维度', value: reembedConfirm.targetDimension},
  {label: '受影响活跃记忆数', value: reembedConfirm.affectedMemoryCount},
])

async function loadAll() {
  const [comp, prov, mod, sl, cred, jobs] = await Promise.all([
    llmApi.completeness(),
    llmApi.listProviders(),
    llmApi.listModels(),
    llmApi.listSlots(),
    llmApi.listCredentials(),
    llmApi.listReembedJobs(1, 1),
  ])
  completeness.value = comp
  providers.value = prov
  models.value = mod
  slots.value = sl
  credentials.value = cred
  activeReembedJob.value = jobs.items[0] || null
}

function openSlotEdit(row: SlotItem) {
  Object.assign(slotForm, {
    slotCode: row.slotCode,
    providerCode: row.providerCode || providers.value[0]?.code || '',
    modelId: row.modelId || '',
    genParamsJson: row.genParamsJson || '{}',
    enabled: row.enabled,
  })
  slotDialog.value = true
}

async function saveSlot() {
  try {
    await llmApi.updateSlot(slotForm.slotCode, {
      providerCode: slotForm.providerCode,
      modelId: slotForm.modelId,
      genParamsJson: slotForm.genParamsJson,
      enabled: slotForm.enabled,
    })
    ElMessage.success('槽位已更新')
    slotDialog.value = false
    await loadAll()
  } catch (err) {
    if (err instanceof ApiError && err.errorCode === 'llm.embedding_dimension_mismatch') {
      const targetModel = models.value.find(
          (m) => m.providerCode === slotForm.providerCode && m.modelId === slotForm.modelId,
      )
      reembedConfirm.targetModelId = targetModel?.id || 0
      reembedConfirm.currentDimension = Number(err.payload?.currentDimension || 0)
      reembedConfirm.targetDimension = Number(err.payload?.targetDimension || 0)
      reembedConfirm.affectedMemoryCount = Number(err.payload?.affectedMemoryCount || 0)
      reembedConfirm.visible = true
    } else if (err instanceof ApiError) {
      ElMessage.error(err.message)
    }
  }
}

async function confirmStartReembed() {
  if (!reembedConfirm.targetModelId) return
  const job = await llmApi.startReembed(reembedConfirm.targetModelId, true)
  activeReembedJob.value = job
  reembedConfirm.visible = false
  slotDialog.value = false
  ElMessage.success(`重嵌入迁移任务 #${job.id} 已发起`)
  await loadAll()
}

function openProviderEdit(row?: ProviderItem) {
  if (row) {
    Object.assign(providerForm, row)
  } else {
    Object.assign(providerForm, {id: 0, code: '', displayName: '', dialect: 'openai', baseUrl: '', enabled: true})
  }
  providerDialog.value = true
}

async function saveProvider() {
  if (providerForm.id) {
    await llmApi.updateProvider(providerForm.id, providerForm)
  } else {
    await llmApi.createProvider(providerForm)
  }
  ElMessage.success('供应商已保存')
  providerDialog.value = false
  await loadAll()
}

function openModelEdit(row?: ModelItem) {
  if (row) {
    Object.assign(modelForm, row)
    const cap = parseCap(row.capabilityJson)
    Object.assign(capForm, {
      vision: cap.vision,
      toolUse: cap.toolUse,
      contextWindow: cap.contextWindow || 128000,
      maxOutputTokens: cap.maxOutputTokens || 8192,
      dimension: cap.dimension || 0,
    })
    try {
      const price = JSON.parse(row.priceJson || '{}') || {}
      Object.assign(priceForm, {
        inputPerMillion: Number(price.inputPerMillion) || 0,
        outputPerMillion: Number(price.outputPerMillion) || 0,
        cachedPerMillion: Number(price.cachedPerMillion) || 0,
      })
    } catch {
      Object.assign(priceForm, {inputPerMillion: 0, outputPerMillion: 0, cachedPerMillion: 0})
    }
  } else {
    Object.assign(modelForm, {
      id: 0,
      providerCode: providers.value[0]?.code || '',
      modelId: '',
      displayName: '',
      capabilityJson: '{}',
      priceJson: '{}',
      enabled: true
    })
    Object.assign(capForm, {
      vision: false,
      toolUse: true,
      contextWindow: 128000,
      maxOutputTokens: 8192,
      dimension: 0,
    })
    Object.assign(priceForm, {
      inputPerMillion: 0,
      outputPerMillion: 0,
      cachedPerMillion: 0,
    })
  }
  modelDialog.value = true
}

async function saveModel() {
  const capPayload: Record<string, any> = {
    vision: capForm.vision,
    toolUse: capForm.toolUse,
    contextWindow: capForm.contextWindow,
    maxOutputTokens: capForm.maxOutputTokens,
  }
  if (capForm.dimension > 0) {
    capPayload.dimension = capForm.dimension
  }
  modelForm.capabilityJson = JSON.stringify(capPayload)

  const hasPrice = priceForm.inputPerMillion > 0 || priceForm.outputPerMillion > 0 || priceForm.cachedPerMillion > 0
  modelForm.priceJson = hasPrice
      ? JSON.stringify({
        inputPerMillion: priceForm.inputPerMillion,
        outputPerMillion: priceForm.outputPerMillion,
        cachedPerMillion: priceForm.cachedPerMillion,
      })
      : '{}'

  if (modelForm.id) {
    await llmApi.updateModel(modelForm.id, modelForm)
  } else {
    await llmApi.createModel(modelForm)
  }
  ElMessage.success('模型已保存')
  modelDialog.value = false
  await loadAll()
}

async function saveCred() {
  await llmApi.addCredential(credForm)
  ElMessage.success('凭证已加密保存')
  credDialog.value = false
  credForm.secretPlain = ''
  await loadAll()
}

async function toggleCred(row: CredentialItem) {
  await llmApi.setCredentialEnabled(row.id, row.status === 'disabled')
  await loadAll()
}

async function removeCred(row: CredentialItem) {
  await llmApi.deleteCredential(row.id)
  await loadAll()
}

onMounted(loadAll)
</script>

<style scoped>
.tab-toolbar {
  margin-bottom: 12px;
  display: flex;
  justify-content: flex-end;
}

.reembed-meta {
  margin-top: 8px;
  font-size: 13px;
  color: #4e5969;
}

.cap-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.meta-text {
  font-size: 12px;
  color: #4e5969;
}

.field-hint {
  font-size: 12px;
  color: #86909c;
  line-height: 1.5;
  margin-top: 4px;
}

.help-icon {
  margin-left: 4px;
  vertical-align: middle;
  color: #86909c;
  cursor: help;
}
</style>
