<script setup>
import { Search, X } from '@lucide/vue'
import { ref } from 'vue'

defineProps({ placeholder: String })
const query = defineModel({ type: String, required: true })
const input = ref(null)
</script>

<template>
  <div class="input-wrap search">
    <Search />
    <input ref="input" v-model="query" type="search" :aria-label="placeholder" :placeholder="placeholder">
    <button v-if="query" class="icon-button" aria-label="清空搜索" @click="query = ''; input.focus()"><X /></button>
  </div>
</template>
