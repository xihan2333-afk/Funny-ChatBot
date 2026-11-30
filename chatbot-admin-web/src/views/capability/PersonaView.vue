<template>
  <el-row :gutter="16">
    <el-col :span="7">
      <el-card shadow="never">
        <template #header>
          <div class="header-bar">
            <span>人格库</span>
            <el-button type="primary" size="small" @click="createNew">新建人格</el-button>
          </div>
        </template>
        <el-table
            :data="personas"
            highlight-current-row
            border
            @current-change="selectPersona"
        >
          <el-table-column prop="name" label="名称"/>
          <el-table-column prop="boundGroupCount" label="绑定群" width="70"/>
          <el-table-column prop="status" label="状态" width="85"/>
        </el-table>
      </el-card>
    </el-col>

    <el-col :span="17">
      <el-card v-if="currentId !== null || creating" shadow="never">
        <template #header>
          <div class="header-bar">
            <span>{{ creating ? '新建人格草稿' : `人格详情：${detailForm.name} (v${detailForm.versionNo})` }}</span>
            <el-space v-if="!creating && currentId">
              <el-button type="primary" size="small" @click="saveDraft">保存草稿</el-button>
              <el-button type="success" size="small" @click="publishVisible = true">发布</el-button>
              <el-button size="small" @click="openVersions">历史版本</el-button>
            </el-space>
            <el-button v-else type="primary" size="small" @click="saveDraft">创建草稿</el-button>
          </div>
        </template>

        <el-tabs v-model="activeTab">
          <el-tab-pane label="七组字段定义" name="definition">
            <el-form label-width="120px" class="persona-form">
              <el-divider content-position="left">1. 基本信息</el-divider>
              <el-row :gutter="16">
                <el-col :span="8">
                  <el-form-item label="人格名称" required>
                    <el-input v-model="detailForm.name" placeholder="如：小趣"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="性别设定">
                    <el-input v-model="personaFields.basicInfo.gender" placeholder="如：未设定 / 女 / 男"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="年龄设定">
                    <el-input v-model="personaFields.basicInfo.age" placeholder="如：不详 / 18岁"/>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-form-item label="设为默认人格">
                <el-switch v-model="detailForm.isDefault"/>
                <span class="field-hint">未单独绑定人格的群聊将使用默认人格</span>
              </el-form-item>

              <el-divider content-position="left">2. 自我设定</el-divider>
              <el-form-item label="身份与定位">
                <el-input
                    v-model="personaFields.selfSetting"
                    type="textarea"
                    :rows="3"
                    placeholder="描述 AI 伙伴的身份背景、核心定位与说话基调，例如：一个爱玩梗、懂点技术、说话简短的群聊 AI 伙伴"
                />
              </el-form-item>

              <el-divider content-position="left">3. 性格与表达风格</el-divider>
              <el-form-item label="性格特征">
                <el-input
                    v-model="personaFields.personalityTraits.text"
                    type="textarea"
                    :rows="2"
                    placeholder="描述性格特点与说话习惯，例如：好奇、随和、有点小傲娇；喜欢接梗但讨厌尬聊"
                />
              </el-form-item>
              <el-form-item label="表达变体/口头禅">
                <div class="list-editor">
                  <div v-for="(v, idx) in personaFields.personalityTraits.variants" :key="idx" class="variant-row">
                    <el-input v-model="v.variantId" placeholder="变体标识（如 warm）" style="width: 150px"/>
                    <el-input v-model="v.text" placeholder="口头禅或表达风格文本" style="flex: 1"/>
                    <el-input-number v-model="v.weight" :min="0" :step="0.5" controls-position="right"
                                     style="width: 110px"/>
                    <el-button link type="danger" @click="personaFields.personalityTraits.variants.splice(idx, 1)">
                      删除
                    </el-button>
                  </div>
                  <el-button size="small" @click="addVariant">+ 添加表达变体</el-button>
                  <div class="field-hint">每次对话按权重随机抽取一种表达变体注入提示词（权重 0 表示不参与抽取）</div>
                </div>
              </el-form-item>

              <el-divider content-position="left">4. 边界与禁忌</el-divider>
              <el-form-item label="禁止行为/话题">
                <el-select
                    v-model="personaFields.boundaryExamples"
                    multiple
                    filterable
                    allow-create
                    default-first-option
                    placeholder="输入后按回车添加，如：不参与站队和吵架"
                    style="width: 100%"
                />
              </el-form-item>

              <el-divider content-position="left">5. 回复示例（正反例锚点）</el-divider>
              <el-form-item label="示例列表">
                <div class="list-editor">
                  <div v-for="(ex, idx) in personaFields.examples" :key="idx" class="example-card">
                    <div class="example-header">
                      <span>示例 #{{ idx + 1 }}</span>
                      <el-button link type="danger" @click="personaFields.examples.splice(idx, 1)">删除</el-button>
                    </div>
                    <el-input v-model="ex.scenario" placeholder="适用场景（如：被群友夸奖时）" style="margin-bottom: 6px"/>
                    <el-input v-model="ex.bad" placeholder="反例（不希望这样回复）" style="margin-bottom: 6px"/>
                    <el-input v-model="ex.good" placeholder="正例（期望的回复风格）"/>
                  </div>
                  <el-button size="small" @click="addExample">+ 添加回复示例</el-button>
                </div>
              </el-form-item>

              <el-divider content-position="left">6. 注意力偏好（评估与调度参数）</el-divider>
              <el-row :gutter="16">
                <el-col :span="8">
                  <el-form-item label="健谈度 (0-100)">
                    <el-input-number v-model="personaFields.attentionPreference.talkativity" :min="0" :max="100"
                                     style="width: 100%"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="主动性 (0-100)">
                    <el-input-number v-model="personaFields.attentionPreference.proactivity" :min="0" :max="100"
                                     style="width: 100%"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="插话倾向 (0-100)">
                    <el-input-number v-model="personaFields.attentionPreference.interjectionTendency" :min="0"
                                     :max="100" style="width: 100%"/>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-row :gutter="16">
                <el-col :span="12">
                  <el-form-item label="感兴趣的话题">
                    <el-select
                        v-model="personaFields.attentionPreference.likedTopics"
                        multiple
                        filterable
                        allow-create
                        default-first-option
                        placeholder="输入后回车，如：技术、游戏"
                        style="width: 100%"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="回避的话题">
                    <el-select
                        v-model="personaFields.attentionPreference.avoidedTopics"
                        multiple
                        filterable
                        allow-create
                        default-first-option
                        placeholder="输入后回车，如：政治、引战"
                        style="width: 100%"
                    />
                  </el-form-item>
                </el-col>
              </el-row>

              <el-divider content-position="left">7. 群聊约束与情绪配置</el-divider>
              <el-form-item label="群聊约束">
                <el-input
                    v-model="personaFields.groupChatConstraints"
                    type="textarea"
                    :rows="2"
                    placeholder="群聊中的特殊约束，例如：发言从简，宁缺毋滥；话题冷却期不主动凑热闹"
                />
              </el-form-item>
              <el-row :gutter="16">
                <el-col :span="8">
                  <el-form-item label="基线情绪">
                    <el-input v-model="personaFields.emotionConfig.defaultLabel" placeholder="如：平静"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="情绪敏感度">
                    <el-input-number v-model="personaFields.emotionConfig.sensitivity" :min="0" :max="5" :step="0.1"
                                     style="width: 100%"/>
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="衰减半衰期(h)">
                    <el-input-number v-model="personaFields.emotionConfig.decayHalfLifeHours" :min="1" :max="168"
                                     style="width: 100%"/>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-form-item label="自定义情绪词汇">
                <el-select
                    v-model="personaFields.emotionConfig.vocabularies"
                    multiple
                    filterable
                    allow-create
                    default-first-option
                    placeholder="留空则使用系统内置八种情绪词汇"
                    style="width: 100%"
                />
              </el-form-item>
              <el-form-item label="情绪语义线索">
                <el-select
                    v-model="personaFields.emotionConfig.semanticCues"
                    multiple
                    filterable
                    allow-create
                    default-first-option
                    placeholder="输入触发情绪波动或回弹的语义线索，回车添加"
                    style="width: 100%"
                />
              </el-form-item>

              <el-collapse style="margin-top: 12px">
                <el-collapse-item title="高级：预览 / 直接编辑原始 JSON" name="rawJson">
                  <el-input v-model="rawJsonPreview" type="textarea" :rows="10" @change="applyRawJson"/>
                </el-collapse-item>
              </el-collapse>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="绑定群与切换历史" name="bindings" :disabled="creating">
            <div class="sub-title">当前绑定群</div>
            <el-table :data="bindings.boundGroups" size="small" border style="margin-bottom: 14px">
              <el-table-column prop="groupName" label="群名称"/>
              <el-table-column prop="groupId" label="群号"/>
              <el-table-column prop="lifecycle" label="状态" width="100"/>
            </el-table>
            <div class="sub-title">切换历史</div>
            <el-table :data="bindings.histories" size="small" border>
              <el-table-column prop="switchedAt" label="时间" width="170"/>
              <el-table-column prop="groupId" label="群号" width="120"/>
              <el-table-column prop="operator" label="操作人" width="100"/>
              <el-table-column prop="reason" label="原因"/>
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="演进提案与人工反馈" name="evolution" :disabled="creating">
            <div class="toolbar">
              <el-button type="warning" size="small" @click="triggerEvo">手动触发演进分析</el-button>
              <el-button type="primary" size="small" @click="feedbackDialog = true">录入人工反馈</el-button>
            </div>
            <el-table :data="proposals" border size="small" style="margin-bottom: 14px">
              <el-table-column prop="id" label="ID" width="90"/>
              <el-table-column prop="status" label="状态" width="120"/>
              <el-table-column prop="proposalItemsJson" label="建议变更" min-width="200" show-overflow-tooltip/>
              <el-table-column label="审阅" width="220">
                <template #default="{ row }">
                  <template v-if="row.status === 'pending_review'">
                    <el-button link type="success" @click="review(row.id, 'accept')">接受</el-button>
                    <el-button link type="primary" @click="openEditAccept(row)">修改后接受</el-button>
                    <el-button link type="danger" @click="rejectProp(row.id)">驳回</el-button>
                  </template>
                  <span v-else>{{ row.reviewRemark || row.status }}</span>
                </template>
              </el-table-column>
            </el-table>

            <div class="sub-title">管理员人工反馈（第五信号源）</div>
            <el-table :data="feedbacks" border size="small">
              <el-table-column prop="tag" label="标签" width="140"/>
              <el-table-column prop="comment" label="说明"/>
              <el-table-column prop="operator" label="操作人" width="100"/>
              <el-table-column prop="createdAt" label="时间" width="170"/>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </el-card>
    </el-col>

    <!-- 人工反馈弹窗 -->
    <el-dialog v-model="feedbackDialog" title="录入管理员人工反馈" width="460px">
      <el-form label-width="90px">
        <el-form-item label="标签">
          <el-select v-model="feedbackForm.tag" style="width: 100%">
            <el-option label="tone_drift (语气漂移)" value="tone_drift"/>
            <el-option label="too_verbose (过于啰嗦)" value="too_verbose"/>
            <el-option label="boundary_issue (边界问题)" value="boundary_issue"/>
            <el-option label="great_reply (优质回复)" value="great_reply"/>
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="feedbackForm.comment" type="textarea" :rows="3"/>
        </el-form-item>
        <el-form-item label="关联 TraceId">
          <el-input v-model="feedbackForm.traceId" placeholder="可选"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="feedbackDialog = false">取消</el-button>
        <el-button type="primary" @click="submitFeedback">提交</el-button>
      </template>
    </el-dialog>

    <!-- 修改后接受弹窗 -->
    <el-dialog v-model="editAcceptDialog.visible" title="修改后接受演进提案" width="520px">
      <el-input v-model="editAcceptDialog.editedItemsJson" type="textarea" :rows="8"/>
      <template #footer>
        <el-button @click="editAcceptDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="confirmEditAccept">确认接受</el-button>
      </template>
    </el-dialog>

    <!-- 版本历史 -->
    <el-drawer v-model="versionDrawer" title="人格历史版本" size="460px">
      <el-table :data="versionList" border size="small">
        <el-table-column prop="versionNo" label="版本" width="70"/>
        <el-table-column prop="createdAt" label="时间" width="170"/>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="warning" @click="rollbackTo(row.versionNo)">回滚</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <VersionPublishDialog
        v-if="currentId"
        v-model:visible="publishVisible"
        entity-kind="persona"
        :entity-key="currentId"
        :publish-executor="executePublish"
        @published="load"
    />
  </el-row>
</template>

<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {ElMessage, ElMessageBox} from 'element-plus'
import VersionPublishDialog from '@/components/VersionPublishDialog.vue'
import {
  personaApi,
  type PersonaFeedbackItem,
  type PersonaProposalItem,
  type PersonaSummary,
  type VersionItem,
} from '@/api/capability'

interface VariantItem {
  variantId: string
  text: string
  weight: number
}

interface ExampleItem {
  scenario: string
  bad: string
  good: string
}

const personas = ref<PersonaSummary[]>([])
const currentId = ref<number | null>(null)
const creating = ref(false)
const activeTab = ref('definition')

const detailForm = reactive({
  name: '',
  isDefault: false,
  versionNo: 1,
  definitionJson: '{}',
})

const personaFields = reactive({
  basicInfo: {
    gender: '未设定',
    age: '不详',
  },
  selfSetting: '',
  personalityTraits: {
    text: '',
    variants: [] as VariantItem[],
  },
  boundaryExamples: [] as string[],
  examples: [] as ExampleItem[],
  attentionPreference: {
    talkativity: 50,
    proactivity: 50,
    interjectionTendency: 30,
    likedTopics: [] as string[],
    avoidedTopics: [] as string[],
  },
  groupChatConstraints: '',
  emotionConfig: {
    defaultLabel: '平静',
    sensitivity: 1.0,
    decayHalfLifeHours: 24,
    vocabularies: [] as string[],
    semanticCues: [] as string[],
  },
})

const extraRootFields = ref<Record<string, any>>({})
const extraEmotionFields = ref<Record<string, any>>({})

function normalizePct(val: unknown, fallback: number): number {
  const num = Number(val)
  if (!Number.isFinite(num)) return fallback
  if (num > 0 && num <= 1) return Math.round(num * 100)
  return Math.max(0, Math.min(100, Math.round(num)))
}

function parseDefinitionToForm(jsonStr: string) {
  let root: Record<string, any> = {}
  try {
    root = JSON.parse(jsonStr || '{}') || {}
  } catch {
    root = {}
  }

  const {
    basicInfo,
    selfSetting,
    personalityTraits,
    boundaryExamples,
    forbiddenPatterns,
    examples,
    attentionPreference,
    groupChatConstraints,
    emotionConfig,
    ...restRoot
  } = root
  extraRootFields.value = restRoot

  personaFields.basicInfo.gender = basicInfo?.gender ?? '未设定'
  personaFields.basicInfo.age = basicInfo?.age ?? '不详'
  personaFields.selfSetting = typeof selfSetting === 'string' ? selfSetting : ''

  personaFields.personalityTraits.text = personalityTraits?.text ?? ''
  const rawVariants = Array.isArray(personalityTraits?.variants) ? personalityTraits.variants : []
  if (rawVariants.length > 0) {
    personaFields.personalityTraits.variants = rawVariants.map((v: any) => ({
      variantId: String(v?.variantId ?? ''),
      text: String(v?.text ?? ''),
      weight: Number.isFinite(Number(v?.weight)) ? Number(v.weight) : 1,
    }))
  } else if (Array.isArray(personalityTraits?.catchphrases) && personalityTraits.catchphrases.length > 0) {
    personaFields.personalityTraits.variants = personalityTraits.catchphrases
        .filter((p: any) => typeof p === 'string' && p.trim())
        .map((p: string, i: number) => ({
          variantId: `catchphrase_${i + 1}`,
          text: p,
          weight: 1,
        }))
  } else {
    personaFields.personalityTraits.variants = []
  }

  const rawBoundaries = Array.isArray(boundaryExamples)
      ? boundaryExamples
      : Array.isArray(forbiddenPatterns)
          ? forbiddenPatterns
          : []
  personaFields.boundaryExamples = rawBoundaries.map((x: any) => String(x))

  personaFields.examples = Array.isArray(examples)
      ? examples.map((ex: any) => ({
        scenario: String(ex?.scenario ?? ''),
        bad: String(ex?.bad ?? ''),
        good: String(ex?.good ?? ''),
      }))
      : []

  const att = attentionPreference || {}
  personaFields.attentionPreference.talkativity = normalizePct(att.talkativity, 50)
  personaFields.attentionPreference.proactivity = normalizePct(att.proactivity ?? att.proactiveness, 50)
  personaFields.attentionPreference.interjectionTendency = normalizePct(att.interjectionTendency, 30)
  const liked = Array.isArray(att.likedTopics) ? att.likedTopics : Array.isArray(att.topicSensitivity) ? att.topicSensitivity : []
  personaFields.attentionPreference.likedTopics = liked.map((x: any) => String(x))
  personaFields.attentionPreference.avoidedTopics = Array.isArray(att.avoidedTopics)
      ? att.avoidedTopics.map((x: any) => String(x))
      : []

  personaFields.groupChatConstraints = typeof groupChatConstraints === 'string' ? groupChatConstraints : ''

  const emo = emotionConfig || {}
  const {defaultLabel, baseLabel, sensitivity, decayHalfLifeHours, vocabularies, semanticCues, ...restEmo} = emo
  extraEmotionFields.value = restEmo
  personaFields.emotionConfig.defaultLabel = defaultLabel ?? baseLabel ?? '平静'
  personaFields.emotionConfig.sensitivity = Number.isFinite(Number(sensitivity)) ? Number(sensitivity) : 1.0
  personaFields.emotionConfig.decayHalfLifeHours = Number.isFinite(Number(decayHalfLifeHours))
      ? Number(decayHalfLifeHours)
      : 24
  personaFields.emotionConfig.vocabularies = Array.isArray(vocabularies) ? vocabularies.map((x: any) => String(x)) : []
  personaFields.emotionConfig.semanticCues = Array.isArray(semanticCues) ? semanticCues.map((x: any) => String(x)) : []
}

function serializeFormToDefinition(): string {
  const payload = {
    ...extraRootFields.value,
    basicInfo: {
      name: detailForm.name.trim(),
      gender: personaFields.basicInfo.gender.trim() || '未设定',
      age: personaFields.basicInfo.age.trim() || '不详',
    },
    selfSetting: personaFields.selfSetting,
    personalityTraits: {
      text: personaFields.personalityTraits.text,
      variants: personaFields.personalityTraits.variants
          .filter((v) => v.variantId.trim() || v.text.trim())
          .map((v, idx) => ({
            variantId: v.variantId.trim() || `variant_${idx + 1}`,
            text: v.text,
            weight: Number.isFinite(Number(v.weight)) ? Number(v.weight) : 1,
          })),
    },
    boundaryExamples: personaFields.boundaryExamples.filter((x) => x.trim()),
    examples: personaFields.examples.filter((ex) => ex.scenario.trim() || ex.bad.trim() || ex.good.trim()),
    attentionPreference: {
      talkativity: personaFields.attentionPreference.talkativity,
      proactivity: personaFields.attentionPreference.proactivity,
      interjectionTendency: personaFields.attentionPreference.interjectionTendency,
      likedTopics: personaFields.attentionPreference.likedTopics,
      avoidedTopics: personaFields.attentionPreference.avoidedTopics,
    },
    groupChatConstraints: personaFields.groupChatConstraints,
    emotionConfig: {
      ...extraEmotionFields.value,
      defaultLabel: personaFields.emotionConfig.defaultLabel.trim() || '平静',
      sensitivity: personaFields.emotionConfig.sensitivity,
      decayHalfLifeHours: personaFields.emotionConfig.decayHalfLifeHours,
      vocabularies: personaFields.emotionConfig.vocabularies,
      semanticCues: personaFields.emotionConfig.semanticCues,
    },
  }
  return JSON.stringify(payload, null, 2)
}

const rawJsonPreview = computed({
  get: () => serializeFormToDefinition(),
  set: (val: string) => {
    detailForm.definitionJson = val
  },
})

function applyRawJson(val: string) {
  try {
    JSON.parse(val)
    parseDefinitionToForm(val)
  } catch {
    ElMessage.warning('JSON 格式有误，请检查括号与引号')
  }
}

function addVariant() {
  personaFields.personalityTraits.variants.push({
    variantId: `v_${personaFields.personalityTraits.variants.length + 1}`,
    text: '',
    weight: 1,
  })
}

function addExample() {
  personaFields.examples.push({scenario: '', bad: '', good: ''})
}

const bindings = reactive<{ boundGroups: any[]; histories: any[] }>({boundGroups: [], histories: []})
const proposals = ref<PersonaProposalItem[]>([])
const feedbacks = ref<PersonaFeedbackItem[]>([])

const publishVisible = ref(false)
const versionDrawer = ref(false)
const versionList = ref<VersionItem[]>([])

const feedbackDialog = ref(false)
const feedbackForm = reactive({tag: 'tone_drift', comment: '', traceId: ''})

const editAcceptDialog = reactive({visible: false, proposalId: 0, editedItemsJson: '[]'})

async function load() {
  personas.value = await personaApi.list()
  if (currentId.value) {
    await loadDetail(currentId.value)
  } else if (personas.value[0]) {
    await selectPersona(personas.value[0])
  }
}

async function selectPersona(row: PersonaSummary | null) {
  if (!row) return
  creating.value = false
  currentId.value = row.id
  await loadDetail(row.id)
}

async function loadDetail(id: number) {
  const [detail, bind, props, fbs] = await Promise.all([
    personaApi.get(id),
    personaApi.bindings(id),
    personaApi.listProposals(id),
    personaApi.listFeedbacks(id),
  ])
  detailForm.name = detail.name
  detailForm.isDefault = detail.isDefault
  detailForm.versionNo = detail.versionNo
  detailForm.definitionJson = detail.definitionJson
  parseDefinitionToForm(detail.definitionJson)
  bindings.boundGroups = bind.boundGroups
  bindings.histories = bind.histories
  proposals.value = props
  feedbacks.value = fbs
}

function createNew() {
  creating.value = true
  currentId.value = null
  activeTab.value = 'definition'
  detailForm.name = ''
  detailForm.isDefault = false
  detailForm.versionNo = 1
  const defaultDef = JSON.stringify({
    basicInfo: {name: '', gender: '未设定', age: '不详'},
    selfSetting: '',
    personalityTraits: {text: '', variants: []},
    boundaryExamples: [],
    examples: [],
    attentionPreference: {
      talkativity: 50,
      proactivity: 50,
      interjectionTendency: 30,
      likedTopics: [],
      avoidedTopics: [],
    },
    groupChatConstraints: '',
    emotionConfig: {defaultLabel: '平静', sensitivity: 1.0, decayHalfLifeHours: 24, vocabularies: [], semanticCues: []},
  })
  detailForm.definitionJson = defaultDef
  parseDefinitionToForm(defaultDef)
}

async function saveDraft() {
  if (!detailForm.name.trim()) {
    ElMessage.warning('请填写人格名称')
    return
  }
  const definitionJson = serializeFormToDefinition()
  detailForm.definitionJson = definitionJson
  if (creating.value) {
    const res = await personaApi.createDraft({
      name: detailForm.name.trim(),
      definitionJson,
      isDefault: detailForm.isDefault,
    })
    creating.value = false
    currentId.value = res.id
    ElMessage.success('人格草稿已创建')
  } else if (currentId.value) {
    await personaApi.saveDraft(currentId.value, {
      name: detailForm.name.trim(),
      definitionJson,
      isDefault: detailForm.isDefault,
    })
    ElMessage.success('人格草稿已保存')
  }
  await load()
}

async function executePublish(overrideReason: string | null) {
  if (!currentId.value) return
  await personaApi.publish(currentId.value, overrideReason)
  ElMessage.success('人格发布成功')
}

async function openVersions() {
  if (!currentId.value) return
  versionList.value = await personaApi.versions(currentId.value)
  versionDrawer.value = true
}

async function rollbackTo(ver: number) {
  if (!currentId.value) return
  await personaApi.rollback(currentId.value, ver)
  ElMessage.success(`已回滚至版本 v${ver}`)
  versionDrawer.value = false
  await load()
}

async function triggerEvo() {
  if (!currentId.value) return
  await personaApi.triggerEvolution(currentId.value)
  ElMessage.success('演进分析已执行')
  await loadDetail(currentId.value)
}

async function review(proposalId: number, decision: string) {
  await personaApi.reviewProposal(proposalId, {decision})
  ElMessage.success('审阅完成')
  if (currentId.value) await loadDetail(currentId.value)
}

function openEditAccept(row: PersonaProposalItem) {
  editAcceptDialog.proposalId = row.id
  editAcceptDialog.editedItemsJson = row.proposalItemsJson
  editAcceptDialog.visible = true
}

async function confirmEditAccept() {
  await personaApi.reviewProposal(editAcceptDialog.proposalId, {
    decision: 'edit_and_accept',
    editedItemsJson: editAcceptDialog.editedItemsJson,
  })
  editAcceptDialog.visible = false
  ElMessage.success('已修改并接受提案')
  if (currentId.value) await loadDetail(currentId.value)
}

async function rejectProp(proposalId: number) {
  const {value} = await ElMessageBox.prompt('请输入驳回理由（将留档供下期演进参考）', '驳回提案')
  await personaApi.reviewProposal(proposalId, {decision: 'reject', remark: value})
  ElMessage.success('已驳回')
  if (currentId.value) await loadDetail(currentId.value)
}

async function submitFeedback() {
  if (!currentId.value) return
  await personaApi.addFeedback(currentId.value, feedbackForm)
  feedbackDialog.value = false
  feedbackForm.comment = ''
  ElMessage.success('反馈已记录')
  await loadDetail(currentId.value)
}

onMounted(load)
</script>

<style scoped>
.header-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.sub-title {
  font-weight: 600;
  margin-bottom: 8px;
}

.persona-form {
  max-width: 820px;
}

.field-hint {
  margin-left: 10px;
  font-size: 12px;
  color: #86909c;
}

.list-editor {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.variant-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.example-card {
  border: 1px solid #e5e6eb;
  border-radius: 6px;
  padding: 10px;
  background: #fafafa;
}

.example-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #4e5969;
  margin-bottom: 6px;
}
</style>
