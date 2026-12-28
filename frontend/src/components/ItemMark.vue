<script setup>
import { computed } from 'vue'
import { Box, Droplets, Files, FlaskConical, Pipette, ShieldCheck, TestTubes } from '@lucide/vue'

const props = defineProps({ name: String, category: String })
const marks = [
  [/手套|口罩|护目|防护|隔离衣/, ShieldCheck, 'blue'],
  [/纸|标签|文具|办公/, Files, 'sand'],
  [/吸头|移液|滴管|枪头/, Pipette, 'violet'],
  [/试管|离心管|冻存管|试管架/, TestTubes, 'teal'],
  [/试剂|烧杯|烧瓶|玻璃|量筒/, FlaskConical, 'teal'],
  [/清洗|消毒|洗液|清洁|酒精/, Droplets, 'blue'],
]
const mark = computed(() => marks.find(([pattern]) => pattern.test(props.name))
  ?? marks.find(([pattern]) => pattern.test(props.category)) ?? [null, Box, 'teal'])
</script>

<template>
  <span class="item-mark" :class="mark[2]" aria-hidden="true"><component :is="mark[1]" /></span>
</template>
