<script setup>
import { computed, ref } from 'vue'
import { ChevronLeft, ChevronRight } from '@lucide/vue'

const props = defineProps({ total: Number, size: Number, unit: String })
const page = defineModel({ type: Number, required: true })
const footer = ref(null)
const pages = computed(() => Math.ceil(props.total / props.size))

function jump(delta) {
  page.value += delta
  footer.value.closest('.list-panel').scrollIntoView({ block: 'start' })
}
</script>

<template>
  <footer ref="footer" class="list-footer">
    <span aria-live="polite">共 {{ total }} {{ unit }}</span>
    <div v-if="pages > 1" class="pager">
      <button class="icon-button" :disabled="page === 1" aria-label="上一页" @click="jump(-1)"><ChevronLeft /></button>
      <span aria-live="polite">{{ page }} / {{ pages }}</span>
      <button class="icon-button" :disabled="page === pages" aria-label="下一页" @click="jump(1)"><ChevronRight /></button>
    </div>
  </footer>
</template>
