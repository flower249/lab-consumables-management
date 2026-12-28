<script setup>
import { computed, ref, watch } from 'vue'
import { ArrowDownLeft, ArrowUpRight, Check, ChevronRight, Inbox, SearchX, X } from '@lucide/vue'
import { formatDate, matches, serial, statuses } from '../display.js'
import ItemMark from './ItemMark.vue'
import ListFooter from './ListFooter.vue'
import SearchField from './SearchField.vue'

const props = defineProps({ ledger: Boolean, rows: Array, admin: Boolean, busy: Boolean })
defineEmits(['open'])
const title = computed(() => props.ledger ? '库存流水' : props.admin ? '申领审核' : '我的申领')
const filters = computed(() => ({ all: '全部', ...(props.ledger ? { in: '入库', out: '出库' } : statuses) }))
const scope = ref('all')
const query = ref('')
const page = ref(1)
const size = 10
const filtered = computed(() => props.rows.filter(row => {
  const state = props.ledger ? (row.delta > 0 ? 'in' : 'out') : row.status
  const id = props.ledger ? row.request_id : row.id
  return (scope.value === 'all' || scope.value === state) &&
    matches(query.value, row.name, row.applicant, row.operator, row.purpose, id && serial(id))
}))
const visible = computed(() => filtered.value.slice((page.value - 1) * size, page.value * size))
watch([scope, query], () => { page.value = 1 })
watch(() => filtered.value.length, count => { page.value = Math.min(page.value, Math.ceil(count / size) || 1) })
</script>

<template>
  <section class="surface list-panel records" aria-labelledby="record-title">
    <div class="list-top">
      <h1 id="record-title">{{ title }}</h1>
      <SearchField v-model="query" :placeholder="ledger ? '搜索耗材、操作人或单号' : '搜索耗材、用途或单号'" />
    </div>
    <div class="scopes" role="group" :aria-label="ledger ? '流水类型' : '申领状态'">
      <button v-for="(label, key) in filters" :key="key" :aria-pressed="key === scope" @click="scope = key">
        {{ label }}<span v-if="key === 'all'">{{ rows.length }}</span>
      </button>
    </div>
    <div v-if="!visible.length" class="empty">
      <SearchX v-if="rows.length" /><Inbox v-else />
      <h3>{{ rows.length ? '没有符合条件的记录' : ledger ? '暂无库存流水' : '暂无申领记录' }}</h3>
      <button v-if="rows.length" class="link" @click="query = ''; scope = 'all'">清除筛选条件</button>
    </div>
    <div v-else-if="ledger">
      <div class="ledger-columns list-label" aria-hidden="true">
        <span>耗材名称</span><span>变动数量</span><span>变动后余额</span>
        <span>操作人</span><span>关联申请</span><span>操作时间</span>
      </div>
      <ul>
        <li v-for="row in visible" :key="row.id" class="ledger-columns ledger-row">
          <div class="item-identity">
            <ItemMark :name="row.name" />
            <div>
              <h2>{{ row.name }}</h2>
              <span v-if="row.request_id" class="mobile-relation">申请 {{ serial(row.request_id) }}</span>
            </div>
          </div>
          <strong class="delta" :class="{ out: row.delta < 0 }">
            <ArrowDownLeft v-if="row.delta > 0" /><ArrowUpRight v-else />
            {{ row.delta > 0 ? '+' : '' }}{{ row.delta.toLocaleString() }} {{ row.unit }}
          </strong>
          <span class="balance"><span class="mobile-label">余额 </span>{{ row.balance.toLocaleString() }} {{ row.unit }}</span>
          <span class="operator"><span class="mobile-label">操作人 </span>{{ row.operator }}</span>
          <span class="relation">{{ row.request_id ? serial(row.request_id) : '—' }}</span>
          <time>{{ formatDate(row.created_at) }}</time>
        </li>
      </ul>
    </div>
    <ul v-else class="requests">
      <li v-for="row in visible" :key="row.id" class="request-row">
        <ItemMark :name="row.name" />
        <div class="request-info">
          <div class="request-title">
            <h2>{{ row.name }} <span class="quantity">× {{ row.quantity.toLocaleString() }} {{ row.unit }}</span></h2>
            <span class="status" :data-status="row.status">{{ statuses[row.status] }}</span>
          </div>
          <p class="request-meta">
            <span>申请 {{ serial(row.id) }}</span><span v-if="admin">{{ row.applicant }}</span>
            <time>{{ formatDate(row.created_at) }}</time>
          </p>
          <p class="request-purpose"><span>用途</span>{{ row.purpose }}</p>
          <p v-if="row.reason" class="request-reason"><span>驳回原因</span>{{ row.reason }}</p>
        </div>
        <div v-if="admin && row.status === 'PENDING'" class="record-actions">
          <button class="secondary reject-link" :disabled="busy" @click="$emit('open', 'reject', row)"><X /> 驳回</button>
          <button class="primary" :disabled="busy" @click="$emit('open', 'approve', row)"><Check /> 通过</button>
        </div>
        <button v-else class="link detail-link" :disabled="busy" @click="$emit('open', 'detail', row)">
          查看详情 <ChevronRight />
        </button>
      </li>
    </ul>
    <ListFooter v-if="filtered.length" v-model="page" :total="filtered.length" :size="size" unit="条记录" />
  </section>
</template>
