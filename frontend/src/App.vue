<script setup>
import { computed, onMounted, ref, watch } from 'vue'

const user = ref(null)
const ready = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const view = ref('库存')
const items = ref([])
const categories = ref([])
const requests = ref([])
const movements = ref([])
const keyword = ref('')
const category = ref('')
const editor = ref(null)
const credentials = ref({ username: '', password: '' })
const statuses = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const admin = computed(() => user.value?.role === 'ADMIN')
const views = computed(() => admin.value ? ['库存', '申领审核', '库存流水'] : ['库存', '我的申领'])
const filteredItems = computed(() => items.value.filter(item =>
  item.name.toLowerCase().includes(keyword.value.trim().toLowerCase()) &&
  (!category.value || item.category === category.value)
))

async function api(path, body) {
  const options = body === undefined ? {} : {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  }
  const response = await fetch('/api' + path, options)
  if (response.status === 401 && path !== '/login') {
    user.value = null
    editor.value = null
  }
  if (!response.ok) {
    const detail = await response.json().catch(() => null)
    throw Object.assign(new Error(detail?.message || '操作失败，请检查输入或稍后重试。'), { status: response.status })
  }
  return response.status === 200 ? response.json() : null
}

async function run(action) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await action()
  } catch (failure) {
    error.value = failure.message
  } finally {
    busy.value = false
  }
}

async function load() {
  if (view.value === '库存') {
    const [inventory, groups] = await Promise.all([api('/items'), api('/categories')])
    items.value = inventory
    categories.value = groups
    if (!groups.includes(category.value)) category.value = ''
  } else if (view.value === '库存流水') {
    movements.value = await api('/admin/movements')
  } else {
    requests.value = await api('/requests')
  }
}

watch(view, () => {
  editor.value = null
  if (user.value) run(load)
})

onMounted(async () => {
  try {
    user.value = await api('/me')
    await run(load)
  } catch (failure) {
    if (failure.status !== 401) error.value = failure.message
  } finally {
    ready.value = true
  }
})

function login() {
  run(async () => {
    user.value = await api('/login', credentials.value)
    credentials.value.password = ''
    view.value = '库存'
    await load()
  })
}

function logout() {
  run(async () => {
    await api('/logout', {})
    user.value = null
    editor.value = null
    items.value = []
    requests.value = []
    movements.value = []
    keyword.value = ''
    category.value = ''
  })
}

function open(kind, row = {}) {
  error.value = ''
  notice.value = ''
  editor.value = { kind, row, name: '', category: '', unit: '', quantity: 1, purpose: '', reason: '' }
}

function save() {
  run(async () => {
    const entry = editor.value
    switch (entry.kind) {
      case '新增耗材':
        await api('/admin/items', { name: entry.name, category: entry.category, unit: entry.unit })
        break
      case '登记入库':
        await api('/admin/items/' + entry.row.id + '/receive', { quantity: entry.quantity })
        break
      case '提交申领':
        await api('/requests', { itemId: entry.row.id, quantity: entry.quantity, purpose: entry.purpose })
        break
      default:
        await api('/admin/requests/' + entry.row.id + '/review', {
          approved: entry.kind === '通过申请', reason: entry.reason
        })
    }
    editor.value = null
    notice.value = entry.kind + '成功'
    await load()
  })
}

function date(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : '—'
}
</script>

<template>
  <header>
    <div class="masthead">
      <strong>实验室耗材管理</strong>
      <div v-if="user" class="actions">
        <span>{{ admin ? '管理员' : '申领人' }} / {{ user.username }}</span>
        <button class="secondary" :disabled="busy" @click="logout">退出</button>
      </div>
    </div>
  </header>
  <main>
    <div v-if="error" class="feedback danger" role="alert">{{ error }}</div>
    <div v-if="notice" class="feedback" role="status">{{ notice }}</div>
    <p v-if="!ready" role="status">正在连接系统…</p>
    <section v-else-if="!user" class="panel login">
      <h1>登录实验室耗材管理</h1>
      <form @submit.prevent="login">
        <label>账号 <input v-model="credentials.username" autocomplete="username" required maxlength="40"></label>
        <label>密码 <input v-model="credentials.password" type="password" autocomplete="current-password" required></label>
        <button :disabled="busy">{{ busy ? '登录中…' : '登录' }}</button>
      </form>
    </section>
    <template v-else>
      <nav aria-label="业务导航">
        <button v-for="tab in views" :key="tab" :disabled="busy"
          :class="{ active: view === tab }" :aria-current="view === tab ? 'page' : undefined"
          @click="view = tab">{{ tab }}</button>
      </nav>
      <section v-if="editor" class="panel editor">
        <h2>{{ editor.kind }} <small>{{ editor.row.name }}</small></h2>
        <form @submit.prevent="save">
          <template v-if="editor.kind === '新增耗材'">
            <label>名称 <input v-model.trim="editor.name" required maxlength="80"></label>
            <label>分类 <input v-model.trim="editor.category" required maxlength="40" list="category-options"></label>
            <datalist id="category-options"><option v-for="group in categories" :key="group" :value="group" /></datalist>
            <label>单位 <input v-model.trim="editor.unit" required maxlength="16" placeholder="例如：包"></label>
          </template>
          <label v-if="['登记入库', '提交申领'].includes(editor.kind)">数量
            <input v-model.number="editor.quantity" type="number" min="1" max="1000000" step="1" required>
          </label>
          <label v-if="editor.kind === '提交申领'">用途 <textarea v-model.trim="editor.purpose" required maxlength="250" /></label>
          <label v-if="editor.kind === '驳回申请'">驳回原因 <textarea v-model.trim="editor.reason" required maxlength="250" /></label>
          <p v-if="editor.kind === '通过申请'">确认后扣减 {{ editor.row.quantity }} {{ editor.row.unit }}。</p>
          <div class="actions">
            <button :disabled="busy">{{ busy ? '处理中…' : '确认' }}</button>
            <button type="button" class="secondary" :disabled="busy" @click="editor = null">取消</button>
          </div>
        </form>
      </section>
      <section class="panel">
        <div class="section-head">
          <h1>{{ view === '库存' ? '耗材库存' : view }}</h1>
          <div class="actions">
            <button class="secondary" :disabled="busy" @click="run(load)">刷新</button>
            <button v-if="view === '库存' && admin" :disabled="busy" @click="open('新增耗材')">新增耗材</button>
          </div>
        </div>
        <p v-if="busy" role="status">正在处理…</p>
        <template v-if="view === '库存'">
          <div class="filters">
            <label>搜索名称 <input v-model="keyword" type="search" placeholder="例如：打印纸"></label>
            <label>分类 <select v-model="category"><option value="">全部</option>
              <option v-for="group in categories" :key="group">{{ group }}</option>
            </select></label>
          </div>
          <p v-if="!filteredItems.length && !busy" class="muted">暂无匹配耗材。</p>
          <ul class="cards">
            <li v-for="item in filteredItems" :key="item.id">
              <div><span class="muted">{{ item.category }}</span><h2>{{ item.name }}</h2></div>
              <p class="stock">{{ item.stock }} <small>{{ item.unit }}</small></p>
              <button class="secondary" :disabled="busy" @click="open(admin ? '登记入库' : '提交申领', item)">
                {{ admin ? '入库' : '申领' }}
              </button>
            </li>
          </ul>
        </template>
        <template v-else-if="view === '库存流水'">
          <p v-if="!movements.length && !busy" class="muted">暂无库存流水。</p>
          <div v-else class="table-scroll"><table>
            <thead><tr><th>时间</th><th>耗材</th><th>操作人</th><th>变动</th><th>余额</th><th>关联申请</th></tr></thead>
            <tbody><tr v-for="row in movements" :key="row.id">
              <td>{{ date(row.created_at) }}</td><td>{{ row.name }}</td><td>{{ row.operator }}</td>
              <td>{{ row.delta > 0 ? '+' : '' }}{{ row.delta }} {{ row.unit }}</td>
              <td>{{ row.balance }}</td><td>{{ row.request_id ?? '—' }}</td>
            </tr></tbody>
          </table></div>
        </template>
        <template v-else>
          <p v-if="!requests.length && !busy" class="muted">暂无申领记录。</p>
          <ul class="records">
            <li v-for="row in requests" :key="row.id">
              <div class="section-head">
                <h2>{{ row.name }} · {{ row.quantity }} {{ row.unit }}</h2>
                <span class="status" :data-status="row.status">{{ statuses[row.status] }}</span>
              </div>
              <p class="muted">申请 {{ row.id }} · {{ row.applicant }} · {{ date(row.created_at) }}</p>
              <p>用途：{{ row.purpose }}</p>
              <p v-if="row.reason">原因：{{ row.reason }}</p>
              <div v-if="admin && row.status === 'PENDING'" class="actions">
                <button :disabled="busy" @click="open('通过申请', row)">通过</button>
                <button class="secondary" :disabled="busy" @click="open('驳回申请', row)">驳回</button>
              </div>
            </li>
          </ul>
        </template>
      </section>
    </template>
  </main>
</template>
