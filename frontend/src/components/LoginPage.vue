<script setup>
import { ref } from 'vue'
import { ArrowRight, CircleAlert, CircleHelp, Eye, EyeOff, LoaderCircle, LockKeyhole, UserRound, X } from '@lucide/vue'
import LabBrand from './LabBrand.vue'

defineProps({ busy: Boolean, error: String })
const emit = defineEmits(['login', 'clear-error'])
const accountKey = 'labstock.rememberedAccount'
let storedName = ''
try { storedName = localStorage.getItem(accountKey) || '' } catch { /* Storage can be disabled. */ }

const username = ref(storedName)
const password = ref('')
const remember = ref(!!storedName)
const showPassword = ref(false)
const capsLock = ref(false)
const help = ref(null)

function submit() {
  const name = username.value.trim()
  emit('login', { username: name, password: password.value }, () => {
    try {
      if (remember.value) localStorage.setItem(accountKey, name)
      else localStorage.removeItem(accountKey)
    } catch { /* Login works with storage disabled. */ }
  })
}
</script>

<template>
  <main class="login-page">
    <section class="login-art" aria-label="实验室耗材申领与库存管理">
      <img class="lab-photo" src="../assets/laboratory.webp" fetchpriority="high" alt="">
      <LabBrand />
      <h1>实验室耗材<br>申领与库存管理</h1>
    </section>
    <section class="login-content" aria-labelledby="welcome">
      <form class="login-form" @submit.prevent="submit" @input="emit('clear-error')">
        <h2 id="welcome">欢迎回来</h2>
        <p>请使用实验室账号登录</p>
        <div class="field">
          <label for="account">账号</label>
          <div class="input-wrap">
            <UserRound />
            <input id="account" v-model="username" name="username" autocomplete="username" required
              placeholder="请输入账号" maxlength="40" pattern=".*\S.*" :disabled="busy" autocapitalize="none" spellcheck="false">
          </div>
        </div>
        <div class="field">
          <label for="password">密码</label>
          <div class="input-wrap">
            <LockKeyhole />
            <input id="password" v-model="password" name="password" :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password" placeholder="请输入密码" required :disabled="busy"
              @keydown="capsLock = $event.getModifierState('CapsLock')"
              @keyup="capsLock = $event.getModifierState('CapsLock')" @blur="capsLock = false">
            <button class="icon-button" type="button" :aria-label="showPassword ? '隐藏密码' : '显示密码'"
              :aria-pressed="showPassword" @click="showPassword = !showPassword">
              <EyeOff v-if="showPassword" /><Eye v-else />
            </button>
          </div>
          <span v-if="capsLock" class="hint" role="status">大写锁定已开启</span>
        </div>
        <div class="login-tools">
          <label class="checkbox"><input v-model="remember" type="checkbox">记住账号</label>
          <button type="button" class="link" @click="help.showModal()"><CircleHelp /> 登录帮助</button>
        </div>
        <p v-if="error" class="alert" role="alert"><CircleAlert />{{ error }}</p>
        <button class="primary login-submit" :disabled="busy">
          <LoaderCircle v-if="busy" class="spin" />{{ busy ? '登录中…' : '登录' }}<ArrowRight v-if="!busy" />
        </button>
      </form>
    </section>
    <dialog ref="help" aria-labelledby="help-title" @click.self="help.close()">
      <div class="modal-body">
        <div class="modal-heading">
          <h2 id="help-title">登录帮助</h2>
          <button class="icon-button" aria-label="关闭" @click="help.close()"><X /></button>
        </div>
        <div class="help-text">
          <h3>如何选择身份？</h3>
          <p>申领人和管理员在同一入口登录，系统根据账号分配相应权限。</p>
          <h3>无法登录怎么办？</h3>
          <p>请检查账号和密码，注意区分大小写。忘记密码或没有账号时，请联系实验室管理员。</p>
          <h3>会保存密码吗？</h3>
          <p>勾选“记住账号”只在此浏览器保存账号名。使用公共电脑时，建议取消勾选并在使用后退出登录。</p>
        </div>
      </div>
    </dialog>
  </main>
</template>
