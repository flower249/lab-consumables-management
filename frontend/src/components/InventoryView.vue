<script setup>
import { computed, ref, watch } from 'vue'
import {
  ArrowRight, ChevronDown, ChevronRight, ClipboardCheck, Clock3, Inbox, LayoutGrid,
  ListFilter, PackageOpen, PackagePlus, Plus, Rows3, SearchX, ShoppingBag,
} from '@lucide/vue'
import { formatDate, matches, serial, statuses } from '../display.js'
import ItemMark from './ItemMark.vue'
import ListFooter from './ListFooter.vue'
import SearchField from './SearchField.vue'

const props = defineProps({
  items: Array, categories: Array, requests: Array, admin: Boolean, busy: Boolean,
})
defineEmits(['open', 'requests'])

const query = ref('')
const category = ref('')
const availability = ref('all')
const grid = ref(false)
const page = ref(1)
const size = 12
const emptyCount = computed(() => props.items.filter(item => !item.stock).length)
const recent = computed(() => {
  if (!props.requests) return []
  return props.admin ? props.requests.filter(r => r.status === 'PENDING') : props.requests
})
const latest = computed(() => recent.value[0])
const filtered = computed(() => props.items.filter(item =>
  matches(query.value, item.name, serial(item.id)) &&
  (!category.value || item.category === category.value) &&
  (availability.value === 'all' || (availability.value === 'available') === (item.stock > 0))
))
const visible = computed(() => filtered.value.slice((page.value - 1) * size, page.value * size))
const filtering = computed(() => query.value || category.value || availability.value !== 'all')
watch([query, category, availability], () => { page.value = 1 })
watch(() => props.categories, groups => { if (!groups.includes(category.value)) category.value = '' })
watch(() => filtered.value.length, count => { page.value = Math.min(page.value, Math.ceil(count / size) || 1) })

function reset() {
  query.value = ''
  category.value = ''
  availability.value = 'all'
}
</script>

<template>
  <div class="overview">
    <section class="stock-summary">
      <h1>库存概览</h1>
      <dl>
        <div><dt>耗材种类</dt><dd>{{ items.length.toLocaleString() }}</dd></div>
        <div><dt>耗材分类</dt><dd>{{ categories.length.toLocaleString() }}</dd></div>
        <div><dt>已缺货</dt><dd>{{ emptyCount.toLocaleString() }}</dd></div>
      </dl>
    </section>
    <section class="surface latest">
      <div class="latest-head">
        <h2>
          <ClipboardCheck v-if="admin" /><Clock3 v-else />
          {{ admin ? '待审核申领' : '最近申领' }}
          <span v-if="admin && requests" class="count">{{ recent.length }}</span>
        </h2>
        <button class="link" :disabled="busy" @click="$emit('requests')">全部申请 <ArrowRight /></button>
      </div>
      <button v-if="latest" class="latest-row" :disabled="busy" @click="$emit('open', 'detail', latest)">
        <span class="latest-item">
          <strong>{{ latest.name }}</strong>
          <span class="number">{{ latest.quantity.toLocaleString() }} {{ latest.unit }}</span>
          <span v-if="!admin" class="status" :data-status="latest.status">{{ statuses[latest.status] }}</span>
        </span>
        <span class="latest-purpose">{{ latest.purpose }}</span>
        <span class="latest-time">
          <span v-if="admin">{{ latest.applicant }}</span><time>{{ formatDate(latest.created_at) }}</time>
        </span>
        <ChevronRight />
      </button>
      <p v-else-if="!requests" class="nothing-new">申领记录加载失败，请刷新重试。</p>
      <p v-else class="nothing-new"><Inbox />{{ admin ? '暂无待审核的申请' : '暂无申领记录' }}</p>
    </section>
  </div>

  <section class="surface list-panel inventory" aria-labelledby="inventory-title">
    <div class="list-top">
      <h2 id="inventory-title">耗材库存</h2>
      <button v-if="admin" class="primary" :disabled="busy" @click="$emit('open', 'create')"><Plus /> 新增耗材</button>
    </div>
    <div class="filters">
      <SearchField v-model="query" placeholder="搜索耗材名称或编号" />
      <label class="select-wrap">
        <ListFilter />
        <select v-model="category" aria-label="耗材分类">
          <option value="">全部分类</option>
          <option v-for="group in categories" :key="group">{{ group }}</option>
        </select>
        <ChevronDown />
      </label>
      <label class="select-wrap">
        <select v-model="availability" aria-label="库存状态">
          <option value="all">全部状态</option>
          <option value="available">有库存</option>
          <option value="empty">已缺货</option>
        </select>
        <ChevronDown />
      </label>
      <button v-if="filtering" class="link reset" @click="reset">重置筛选</button>
      <div class="switch-view" role="group" aria-label="库存展示方式">
        <button class="icon-button" :aria-pressed="!grid" aria-label="列表视图" title="列表视图" @click="grid = false"><Rows3 /></button>
        <button class="icon-button" :aria-pressed="grid" aria-label="卡片视图" title="卡片视图" @click="grid = true"><LayoutGrid /></button>
      </div>
    </div>

    <div v-if="!visible.length" class="empty">
      <SearchX v-if="filtering" /><PackageOpen v-else />
      <h3>{{ filtering ? '没有匹配的耗材' : '还没有耗材' }}</h3>
      <button v-if="filtering" class="link" @click="reset">清除筛选条件</button>
      <p v-else-if="admin">点击「新增耗材」建立第一条库存记录。</p>
    </div>
    <div v-else class="items" :class="{ grid }">
      <div class="item-columns list-label" aria-hidden="true">
        <span>耗材名称</span><span>分类</span><span>当前库存</span><span>库存状态</span><span>操作</span>
      </div>
      <ul>
        <li v-for="item in visible" :key="item.id" class="item-columns item-row">
          <div class="item-identity">
            <ItemMark :name="item.name" :category="item.category" />
            <div><h3>{{ item.name }}</h3><span class="serial">{{ serial(item.id) }}</span></div>
          </div>
          <span class="item-category">{{ item.category }}</span>
          <span class="stock-number"><b>{{ item.stock.toLocaleString() }}</b> {{ item.unit }}</span>
          <span class="status" :data-status="item.stock ? 'AVAILABLE' : 'EMPTY'">{{ item.stock ? '有库存' : '已缺货' }}</span>
          <button class="soft" :disabled="busy" @click="$emit('open', admin ? 'receive' : 'apply', item)">
            <PackagePlus v-if="admin" /><ShoppingBag v-else />{{ admin ? '入库' : '申领' }}
          </button>
        </li>
      </ul>
    </div>
    <ListFooter v-if="filtered.length" v-model="page" :total="filtered.length" :size="size" unit="种耗材" />
  </section>
</template>
