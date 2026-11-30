<template>
  <el-card shadow="never">
    <template #header><span>链路查询（Trace 瀑布图）</span></template>
    <el-form :inline="true" class="mb-3">
      <el-form-item label="群组">
        <GroupSelector v-model="group"/>
      </el-form-item>
      <el-form-item label="槽位">
        <el-input v-model="slotCode" placeholder="如 chat_main" clearable style="width: 140px"/>
      </el-form-item>
      <el-form-item label="Trace ID">
        <el-input v-model="directTraceId" placeholder="直接输入 traceId" clearable style="width: 240px"/>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="doSearch">检索链路</el-button>
        <el-button v-if="directTraceId" @click="loadSpanTree(directTraceId)">查看指定 Trace</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="16">
      <el-col :span="7">
        <el-table
            :data="traceRows"
            highlight-current-row
            size="small"
            border
            row-class-name="trace-row"
            empty-text="暂无链路，请点击「检索链路」"
            @row-click="(r: { traceId: string }) => loadSpanTree(r.traceId)"
        >
          <el-table-column label="Trace ID（点击查看 Span）" min-width="200">
            <template #default="{ row }">
              <div class="trace-cell">
                <el-link
                    type="primary"
                    :underline="false"
                    class="trace-id-link"
                    :class="{ 'is-active': activeTraceId === row.traceId }"
                    :title="row.traceId"
                    @click.stop="loadSpanTree(row.traceId)"
                >
                  {{ row.traceId }}
                </el-link>
                <el-button
                    link
                    size="small"
                    class="copy-btn"
                    title="复制 Trace ID"
                    @click.stop="copyTraceId(row.traceId)"
                >
                  复制
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </el-col>
      <el-col :span="17">
        <div v-if="activeTraceId" class="trace-detail-header">
          <span>当前 Trace：</span>
          <code class="trace-code">{{ activeTraceId }}</code>
        </div>
        <div v-else class="trace-placeholder">
          请点击左侧列表中的 Trace ID 查看对应的 Span 瀑布图
        </div>
        <TraceWaterfall v-if="activeTraceId" :spans="spans"/>
      </el-col>
    </el-row>
  </el-card>
</template>

<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useRoute} from 'vue-router'
import {ElMessage} from 'element-plus'
import GroupSelector from '@/components/GroupSelector.vue'
import TraceWaterfall, {type TraceSpanItem} from '@/components/TraceWaterfall.vue'
import {getTrace, searchTraces} from '@/api/observe'

interface GroupTriple {
  platform: string
  botId: string
  groupId: string
}

const route = useRoute()
const group = ref<GroupTriple | null>(null)
const slotCode = ref('')
const directTraceId = ref('')
const traceIds = ref<string[]>([])
const activeTraceId = ref('')
const spans = ref<TraceSpanItem[]>([])
const loading = ref(false)

const traceRows = computed(() => traceIds.value.map((traceId) => ({traceId})))

async function doSearch() {
  loading.value = true
  try {
    activeTraceId.value = ''
    spans.value = []
    if (directTraceId.value.trim()) {
      traceIds.value = [directTraceId.value.trim()]
      return
    }
    traceIds.value = await searchTraces({
      platform: group.value?.platform,
      botId: group.value?.botId,
      groupId: group.value?.groupId,
      slotCode: slotCode.value || undefined,
    })
  } finally {
    loading.value = false
  }
}

async function loadSpanTree(traceId: string) {
  if (!traceId) return
  activeTraceId.value = traceId
  spans.value = await getTrace(traceId)
}

async function copyTraceId(traceId: string) {
  try {
    await navigator.clipboard.writeText(traceId)
    ElMessage.success('已复制 Trace ID')
  } catch {
    ElMessage.info(traceId)
  }
}

onMounted(() => {
  const qTrace = route.query.traceId as string | undefined
  if (qTrace) {
    directTraceId.value = qTrace
    traceIds.value = [qTrace]
    loadSpanTree(qTrace)
  }
})
</script>

<style scoped>
:deep(.trace-row) {
  cursor: pointer;
}

.trace-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.trace-id-link {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  justify-content: flex-start;
}

.trace-id-link.is-active {
  font-weight: 700;
  text-decoration: underline;
}

.copy-btn {
  flex-shrink: 0;
  font-size: 12px;
}

.trace-detail-header {
  margin-bottom: 10px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.trace-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  background: #f4f6f8;
  padding: 2px 8px;
  border-radius: 4px;
}

.trace-placeholder {
  color: #86909c;
  padding: 36px 0;
  text-align: center;
  border: 1px dashed #dcdfe6;
  border-radius: 4px;
}
</style>
