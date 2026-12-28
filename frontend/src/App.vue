<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Boxes, CircleAlert, CircleCheck, ClipboardList, History, LoaderCircle, LogOut, RefreshCw, X } from '@lucide/vue'
import { api, submitAction } from './api.js'
import LabBrand from './components/LabBrand.vue'
import LoginPage from './components/LoginPage.vue'
import InventoryView from './components/InventoryView.vue'
import RecordView from './components/RecordView.vue'
import ActionDialog from './components/ActionDialog.vue'

const user = ref(null)
const ready = ref(false)
const loaded = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const view = ref('inventory')
const items = ref([])
const categories = ref([])
const requests = ref([])
const movements = ref([])
const editor = ref(null)
const admin = computed(() => user.value?.role === 'ADMIN')
const tabs = computed(() => [
  { id: 'inventory', title: '耗材库存', icon: Boxes },
  { id: 'requests', title: admin.value ? '申领审核' : '我的申领', icon: ClipboardList },
  ...(admin.value ? [{ id: 'movements', title: '库存流水', icon: History }] : []),
])

let noticeTimer
function notify(message = '') {
  clearTimeout(noticeTimer)
  notice.value = message
  if (message) noticeTimer = setTimeout(() => { notice.value = '' }, 3200)
}
onBeforeUnmount(() => clearTimeout(noticeTimer))

function clearSession() {
  user.value = null
  editor.value = null
  view.value = 'inventory'
  loaded.value = false
  items.value = []
  categories.value = []
  requests.value = []
  movements.value = []
  notify()
}

async function run(action) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notify()
  try {
    await action()
  } catch (failure) {
    if (failure.status === 401 && user.value) {
      clearSession()
      error.value = '登录已过期，请重新登录。'
    } else if (ready.value || failure.status !== 401) {
      error.value = failure.message
    }
  } finally {
    busy.value = false
  }
}

// A failed overview or category lookup should not hide the inventory.
async function optionalList(path) {
  try {
    return await api(path)
  } catch (failure) {
    if (failure.status === 401) throw failure
    return null
  }
}

async function load() {
  if (view.value === 'inventory') {
    const [stock, groups, applications] = await Promise.all([
      api('/items'), optionalList('/categories'), optionalList('/requests'),
    ])
    items.value = stock
    categories.value = groups ?? [...new Set(stock.map(item => item.category))].sort()
    requests.value = applications
  } else if (view.value === 'movements') {
    movements.value = await api('/admin/movements')
  } else {
    requests.value = await api('/requests')
  }
  loaded.value = true
}

onMounted(async () => {
  await run(async () => {
    user.value = await api('/me')
    await load()
  })
  ready.value = true
})

function login(credentials, rememberName) {
  run(async () => {
    user.value = await api('/login', credentials)
    rememberName()
    await load()
  })
}

function logout() {
  run(async () => {
    await api('/logout', {})
    clearSession()
  })
}

function navigate(next) {
  run(async () => {
    if (view.value !== next) {
      view.value = next
      loaded.value = false
      window.scrollTo(0, 0)
    }
    await load()
  })
}

function refresh() {
  run(async () => {
    await load()
    notify(view.value === 'inventory' && !requests.value ? '库存已刷新，申领记录暂时不可用' : '数据已刷新')
  })
}

function edit(kind, row) {
  error.value = ''
  notify()
  editor.value = kind ? { kind, row } : null
}

function save(form) {
  run(async () => {
    const messages = {
      create: '耗材已新增，可以登记入库',
      receive: '入库成功，库存已更新',
      apply: '申领已提交，请等待审核',
      approve: '已通过申请并扣减库存',
      reject: '已驳回申请',
    }
    const message = messages[editor.value.kind]
    await submitAction(editor.value, form)
    edit(null)
    notify(message)
    try {
      await load()
    } catch (failure) {
      if (failure.status === 401) throw failure
      error.value = message + '。列表未更新，请刷新查看。'
    }
  })
}
</script>

<template>
  <div v-if="!ready" class="splash" role="status"><LabBrand /><LoaderCircle class="spin" /> 正在连接系统…</div>
  <LoginPage v-else-if="!user" :busy="busy" :error="error" @login="login" @clear-error="error = ''" />
  <template v-else>
    <header class="topbar">
      <div class="shell topbar-inner">
        <LabBrand />
        <nav aria-label="业务导航">
          <button v-for="tab in tabs" :key="tab.id" :disabled="busy"
            :aria-current="view === tab.id ? 'page' : undefined" @click="navigate(tab.id)">
            <component :is="tab.icon" />{{ tab.title }}
          </button>
        </nav>
        <div class="account">
          <button type="button" class="refresh" title="刷新当前页" :disabled="busy" aria-label="刷新" @click="refresh">
            <RefreshCw :class="{ spin: busy && !editor }" /><span>刷新</span>
          </button>
          <span class="avatar" aria-hidden="true">{{ user.username[0].toUpperCase() }}</span>
          <div class="account-name"><strong>{{ user.username }}</strong><span>{{ admin ? '管理员' : '申领人' }}</span></div>
          <button type="button" class="icon-button logout" aria-label="退出登录" title="退出登录" :disabled="busy" @click="logout"><LogOut /></button>
        </div>
      </div>
    </header>

    <main class="shell workspace" :aria-busy="busy">
      <div v-if="error && !editor" class="alert page-error" role="alert">
        <CircleAlert /><span>{{ error }}</span>
        <button class="link" :disabled="busy" @click="refresh">重新加载</button>
      </div>
      <div v-if="!loaded && busy" class="loading" role="status"><LoaderCircle class="spin" />正在加载…</div>
      <template v-if="loaded">
        <InventoryView v-if="view === 'inventory'" :items="items" :categories="categories"
          :requests="requests" :admin="admin" :busy="busy" @open="edit" @requests="navigate('requests')" />
        <RecordView v-else :key="view" :ledger="view === 'movements'" :admin="admin" :busy="busy"
          :rows="view === 'movements' ? movements : requests" @open="edit" />
      </template>
    </main>
    <ActionDialog v-if="editor" :key="editor.kind" v-bind="editor" :admin="admin" :categories="categories"
      :busy="busy" :error="error" @clear-error="error = ''" @open="edit" @close="edit(null)" @save="save" />
    <Transition name="toast">
      <div v-if="notice" class="toast" role="status">
        <CircleCheck />{{ notice }}
        <button class="icon-button" aria-label="关闭提示" @click="notify()"><X /></button>
      </div>
    </Transition>
  </template>
</template>
