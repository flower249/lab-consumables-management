<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { CircleAlert, LoaderCircle, Minus, Plus, X } from '@lucide/vue'
import { formatDate, serial, statuses } from '../display.js'
import ItemMark from './ItemMark.vue'

const props = defineProps({
  kind: String, row: Object, categories: Array, admin: Boolean, busy: Boolean, error: String,
})
const emit = defineEmits(['close', 'save', 'open', 'clear-error'])
const form = reactive({ name: '', category: '', unit: '', quantity: 1, purpose: '', reason: '' })
const titles = { create: '新增耗材', receive: '登记入库', apply: '提交申领', approve: '通过申请', reject: '驳回申请', detail: '申领详情' }
const actions = { create: '确认新增', receive: '确认入库', apply: '提交申领', approve: '确认通过', reject: '确认驳回' }
const isQuantity = computed(() => ['receive', 'apply'].includes(props.kind))
const dialog = ref(null)
const limit = 1000000
const validCount = computed(() => Number.isInteger(form.quantity) && form.quantity >= 1 && form.quantity <= limit)

onMounted(() => {
  dialog.value.showModal()
  dialog.value.querySelector('input, textarea')?.focus()
})
onBeforeUnmount(() => dialog.value.close())

function step(delta) {
  form.quantity = Math.min(limit, Math.max(1, Math.trunc(Number(form.quantity) || 0) + delta))
  emit('clear-error')
}
</script>

<template>
  <dialog ref="dialog" aria-labelledby="dialog-title" @cancel.prevent="!busy && emit('close')"
    @click.self="!busy && emit('close')">
    <form class="modal-body" @submit.prevent="kind !== 'detail' && emit('save', form)" @input="emit('clear-error')">
      <div class="modal-heading">
        <h2 id="dialog-title">{{ titles[kind] }}</h2>
        <button type="button" class="icon-button" :disabled="busy" aria-label="关闭" @click="emit('close')"><X /></button>
      </div>
      <div v-if="kind === 'create'" class="modal-fields">
        <label class="field">耗材名称
          <input v-model.trim="form.name" maxlength="80" required pattern=".*\S.*" placeholder="例如，标签纸" :disabled="busy">
        </label>
        <div class="field-pair">
          <label class="field">分类
            <input v-model.trim="form.category" maxlength="40" list="groups" placeholder="选择或输入"
              required pattern=".*\S.*" :disabled="busy">
            <datalist id="groups"><option v-for="name in categories" :key="name" :value="name" /></datalist>
          </label>
          <label class="field">单位
            <input v-model.trim="form.unit" maxlength="16" required pattern=".*\S.*" placeholder="例如，包" :disabled="busy">
          </label>
        </div>
        <p class="hint">新增耗材的初始库存为 0，可在库存列表登记入库。</p>
      </div>

      <div v-else class="modal-fields">
        <div class="selected-item" :class="{ 'long-item': row.name.length > 16 || row.unit.length > 4 }">
          <ItemMark :name="row.name" :category="row.category" />
          <div class="selected-name">
            <h3>{{ row.name }}</h3>
            <p>{{ isQuantity ? row.category : '申请 ' + serial(row.id) }}</p>
          </div>
          <div class="selected-count">
            <small>{{ isQuantity ? '当前库存' : '申领数量' }}</small>
            <b>{{ (isQuantity ? row.stock : row.quantity).toLocaleString() }} {{ row.unit }}</b>
          </div>
        </div>
        <template v-if="isQuantity">
          <div class="field">
            <label for="quantity">{{ kind === 'receive' ? '入库数量' : '申领数量' }}（{{ row.unit }}）</label>
            <div class="stepper">
              <button type="button" class="icon-button" :disabled="busy || form.quantity <= 1" aria-label="减少数量" @click="step(-1)"><Minus /></button>
              <input id="quantity" v-model.number="form.quantity" type="number" min="1" :max="limit" step="1" inputmode="numeric" required :disabled="busy">
              <button type="button" class="icon-button" :disabled="busy || form.quantity >= limit" aria-label="增加数量" @click="step(1)"><Plus /></button>
            </div>
            <p v-if="kind === 'receive' && validCount" class="hint">入库后预计剩余 <b>{{ (row.stock + form.quantity).toLocaleString() }} {{ row.unit }}</b></p>
            <p v-else-if="kind === 'apply' && form.quantity > row.stock" class="hint warning">已超出当前库存。可以提交，补货后才能审核通过。</p>
          </div>
          <label v-if="kind === 'apply'" class="field">
            <span>用途 <small>{{ form.purpose.length }} / 250</small></span>
            <textarea v-model.trim="form.purpose" maxlength="250" required :disabled="busy" placeholder="请简要说明使用场景"></textarea>
          </label>
        </template>
        <template v-else>
          <dl class="request-details">
            <div v-if="kind === 'detail'"><dt>申领状态</dt><dd><span class="status" :data-status="row.status">{{ statuses[row.status] }}</span></dd></div>
            <div><dt>申领人</dt><dd>{{ row.applicant }}</dd></div>
            <div><dt>提交时间</dt><dd>{{ formatDate(row.created_at) }}</dd></div>
            <div><dt>用途</dt><dd>{{ row.purpose }}</dd></div>
            <div v-if="row.reviewed_at"><dt>审核时间</dt><dd>{{ formatDate(row.reviewed_at) }}</dd></div>
            <div v-if="row.reason"><dt>驳回原因</dt><dd>{{ row.reason }}</dd></div>
          </dl>
          <p v-if="kind === 'approve' && !error" class="info">通过后将扣减 <b>{{ row.quantity }} {{ row.unit }}</b> 库存，并记录出库流水。</p>
          <label v-if="kind === 'reject'" class="field">
            <span>驳回原因 <small>{{ form.reason.length }} / 250</small></span>
            <textarea v-model.trim="form.reason" maxlength="250" required :disabled="busy" placeholder="请填写原因，申领人可以查看"></textarea>
          </label>
        </template>
      </div>
      <p v-if="error" class="alert" role="alert"><CircleAlert />{{ error }}</p>
      <div v-if="kind === 'detail'" class="modal-actions">
        <template v-if="admin && row.status === 'PENDING'">
          <button type="button" class="secondary reject-link" @click="emit('open', 'reject', row)">驳回</button>
          <button type="button" class="primary" @click="emit('open', 'approve', row)">通过</button>
        </template>
        <button v-else type="button" class="primary" @click="emit('close')">关闭</button>
      </div>
      <div v-else class="modal-actions">
        <button type="button" class="secondary" :disabled="busy" @click="emit('close')">取消</button>
        <button type="submit" class="primary" :class="{ danger: kind === 'reject' }" :disabled="busy">
          <LoaderCircle v-if="busy" class="spin" />{{ busy ? '处理中…' : actions[kind] }}
        </button>
      </div>
    </form>
  </dialog>
</template>
