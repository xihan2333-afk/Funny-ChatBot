<template>
  <el-card shadow="never">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="黑名单" name="blacklist">
        <div class="toolbar">
          <el-input v-model="newBlack.userId" placeholder="userId" style="width: 160px"/>
          <el-select v-model="newBlack.scope" style="width: 120px">
            <el-option label="global" value="global"/>
            <el-option label="group" value="group"/>
          </el-select>
          <el-input v-model="newBlack.reason" placeholder="原因" style="width: 200px"/>
          <el-button type="primary" @click="addBlack">新增黑名单</el-button>
        </div>
        <el-table :data="blacklist" border stripe>
          <el-table-column prop="scope" label="范围" width="90"/>
          <el-table-column prop="userId" label="User ID" width="150"/>
          <el-table-column prop="groupId" label="Group ID" width="140"/>
          <el-table-column prop="reason" label="原因"/>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button link type="danger" @click="delBlack(row.id)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="分级过滤词库" name="words">
        <div class="toolbar">
          <el-input v-model="newWord.word" placeholder="敏感词" style="width: 180px"/>
          <el-select v-model="newWord.level" style="width: 120px">
            <el-option label="block" value="block"/>
            <el-option label="review" value="review"/>
          </el-select>
          <el-button type="primary" @click="addWord">新增词条</el-button>
          <el-button @click="openCandidates">从拦截/拒发记录转候选词</el-button>
        </div>
        <el-table :data="filterWords" border stripe>
          <el-table-column prop="word" label="词条" width="180"/>
          <el-table-column prop="level" label="级别" width="100"/>
          <el-table-column prop="source" label="来源" width="160"/>
          <el-table-column label="启用" width="90">
            <template #default="{ row }">
              <el-switch :model-value="row.enabled" @change="(v: boolean) => toggleWord(row, v)"/>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button link type="danger" @click="delWord(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="域名黑名单" name="domains">
        <el-form label-width="110px">
          <el-form-item label="禁止域名列表">
            <el-select v-model="domains" multiple filterable allow-create default-first-option style="width: 100%"/>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="saveDomains">保存域名黑名单</el-button>
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="频控、指纹与熔断阈值" name="thresholds">
        <el-alert
            type="info"
            :closable="false"
            show-icon
            title="所有阈值保存后将即时热更新，无需重启服务。"
            style="margin-bottom: 16px"
        />
        <el-form label-width="220px" class="threshold-form">
          <template v-for="group in thresholdGroups" :key="group.title">
            <el-divider content-position="left">{{ group.title }}</el-divider>
            <el-form-item v-for="meta in group.items" :key="meta.key">
              <template #label>
                <div class="threshold-label">
                  <span>{{ meta.label }}</span>
                  <code class="threshold-key">{{ meta.key }}</code>
                </div>
              </template>
              <div class="threshold-control">
                <el-switch
                    v-if="meta.type === 'boolean'"
                    v-model="thresholds[meta.key]"
                    active-value="true"
                    inactive-value="false"
                    active-text="已开启"
                    inactive-text="已关闭"
                />
                <el-input
                    v-else
                    v-model="thresholds[meta.key]"
                    style="width: 240px"
                >
                  <template v-if="meta.unit" #append>{{ meta.unit }}</template>
                </el-input>
                <div class="threshold-desc">{{ meta.desc }}</div>
              </div>
            </el-form-item>
          </template>
          <el-form-item v-for="extraKey in extraThresholdKeys" :key="extraKey" :label="extraKey">
            <el-input v-model="thresholds[extraKey]" style="width: 240px"/>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="saveThresholds">保存阈值</el-button>
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="注入特征规则" name="injection">
        <div class="toolbar">
          <el-input v-model="newPattern" placeholder="输入正则表达式或特征关键词" style="width: 320px"/>
          <el-button type="primary" @click="addRule">新增规则</el-button>
        </div>
        <el-table :data="injectionRules" border stripe>
          <el-table-column prop="id" label="#" width="60"/>
          <el-table-column prop="pattern" label="特征模式"/>
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button link type="danger" @click="delRule(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-drawer v-model="candidateDrawer" title="近期快筛拦截/拒发记录（一键转候选词）" size="580px">
      <el-table :data="candidates" border size="small">
        <el-table-column prop="eventId" label="ID" width="80"/>
        <el-table-column prop="detailJson" label="详情" min-width="220" show-overflow-tooltip/>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="promote(row)">转候选词</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </el-card>
</template>

<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {ElMessage, ElMessageBox} from 'element-plus'
import {
  type BlacklistItem,
  type FilterCandidateEvent,
  type FilterWordItem,
  type InjectionRuleItem,
  securityApi,
} from '@/api/security'

const activeTab = ref('blacklist')
const blacklist = ref<BlacklistItem[]>([])
const filterWords = ref<FilterWordItem[]>([])
const domains = ref<string[]>([])
const thresholds = reactive<Record<string, string>>({})
const injectionRules = ref<InjectionRuleItem[]>([])

const newBlack = reactive({scope: 'global', userId: '', reason: ''})
const newWord = reactive({word: '', level: 'block'})
const newPattern = ref('')

const candidateDrawer = ref(false)
const candidates = ref<FilterCandidateEvent[]>([])

interface ThresholdMeta {
  key: string
  label: string
  desc: string
  unit?: string
  type?: 'number' | 'boolean'
}

const thresholdGroups: { title: string; items: ThresholdMeta[] }[] = [
  {
    title: '频率控制（防刷与越权拦截）',
    items: [
      {
        key: 'security.freq.heavyTaskPerUserDaily',
        label: '单用户每日重任务上限',
        desc: '单个群内，同一用户每天最多可触发的重任务（生图、调研等）次数，超出将触发频控拦截。',
        unit: '次/天',
      },
      {
        key: 'security.freq.heavyTaskPerGroupDaily',
        label: '单群每日重任务上限',
        desc: '单个群每天允许执行的重任务总次数上限，防止后台任务资源被刷爆。',
        unit: '次/天',
      },
      {
        key: 'security.freq.runCodePerGroupDaily',
        label: '单群每日代码执行上限',
        desc: '单个群每天允许调用代码沙箱（runCode）的最高次数。',
        unit: '次/天',
      },
      {
        key: 'security.freq.mandateDenyPerHour',
        label: '同用户每小时越权告警阈值',
        desc: '同一用户在 1 小时内尝试越权调用受限工具被拒绝达到此次数时，触发安全告警。',
        unit: '次/小时',
      },
    ],
  },
  {
    title: '提示词防泄漏（出站指纹检测）',
    items: [
      {
        key: 'security.screen.fingerprintEnabled',
        label: '提示词指纹防泄漏开关',
        desc: '开启后，若模型输出内容包含系统提示词片段（防套话/防泄漏），将被自动拦截。',
        type: 'boolean',
      },
      {
        key: 'security.screen.fingerprintThreshold',
        label: '指纹连续命中字符数',
        desc: '输出文本与系统提示词连续重合达到多少个字符时判定为泄漏并拦截（建议 20~50）。',
        unit: '字符',
      },
    ],
  },
  {
    title: '成本熔断阈值（防超支保护）',
    items: [
      {
        key: 'security.breaker.globalDailyLimit',
        label: '全局日成本熔断阈值',
        desc: '所有群聊与任务当日累计模型花费达到此金额时，触发全局熔断并暂停非必要模型调用。',
        unit: '元/天',
      },
      {
        key: 'security.breaker.groupDailyLimit',
        label: '单群日成本熔断阈值',
        desc: '单个群当日累计模型花费达到此金额时，触发该群成本熔断。',
        unit: '元/天',
      },
    ],
  },
]

const knownThresholdKeys = new Set(thresholdGroups.flatMap((g) => g.items.map((i) => i.key)))
const extraThresholdKeys = computed(() => Object.keys(thresholds).filter((k) => !knownThresholdKeys.has(k)))

async function load() {
  const [bl, fw, dom, th, inj] = await Promise.all([
    securityApi.listBlacklist(),
    securityApi.listFilterWords(),
    securityApi.getDomainBlacklist(),
    securityApi.getThresholds(),
    securityApi.listInjectionRules(),
  ])
  blacklist.value = bl
  filterWords.value = fw
  domains.value = dom
  Object.assign(thresholds, th)
  injectionRules.value = inj
}

async function addBlack() {
  await securityApi.addBlacklist(newBlack)
  newBlack.userId = ''
  newBlack.reason = ''
  ElMessage.success('已加入黑名单')
  await load()
}

async function delBlack(id: number) {
  await securityApi.removeBlacklist(id)
  await load()
}

async function addWord() {
  await securityApi.addFilterWord(newWord)
  newWord.word = ''
  ElMessage.success('词条已添加')
  await load()
}

async function toggleWord(row: FilterWordItem, v: boolean) {
  await securityApi.setFilterWordEnabled(row.id, v)
  row.enabled = v
}

async function delWord(id: number) {
  await securityApi.removeFilterWord(id)
  await load()
}

async function saveDomains() {
  await securityApi.updateDomainBlacklist(domains.value)
  ElMessage.success('域名黑名单已刷新')
}

async function saveThresholds() {
  await securityApi.updateThresholds(thresholds)
  ElMessage.success('阈值已热更新')
}

async function addRule() {
  if (!newPattern.value.trim()) return
  await securityApi.addInjectionRule(newPattern.value.trim())
  newPattern.value = ''
  ElMessage.success('规则已添加')
  await load()
}

async function delRule(id: number) {
  await securityApi.deleteInjectionRule(id)
  await load()
}

async function openCandidates() {
  candidates.value = await securityApi.listFilterCandidates(50)
  candidateDrawer.value = true
}

async function promote(row: FilterCandidateEvent) {
  const {value} = await ElMessageBox.prompt('请确认或微调要加入过滤词库的候选词', '一键转候选词', {
    inputValue: '',
  })
  await securityApi.promoteFilterWord(row.eventId, value || undefined, 'block')
  ElMessage.success('已转为过滤词条并刷新词库')
  await load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.threshold-form {
  max-width: 780px;
}

.threshold-label {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  line-height: 1.3;
  padding-top: 4px;
}

.threshold-key {
  font-size: 11px;
  color: #86909c;
  font-weight: normal;
}

.threshold-control {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.threshold-desc {
  font-size: 12px;
  color: #86909c;
  line-height: 1.4;
}
</style>
