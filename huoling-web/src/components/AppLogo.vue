<template>
  <svg :width="size" :height="size" viewBox="0 0 32 32" aria-hidden="true">
    <defs>
      <linearGradient :id="`${gid}-bg`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="#1677ff" />
        <stop offset="1" stop-color="#722ed1" />
      </linearGradient>
    </defs>
    <rect width="32" height="32" rx="8" :fill="`url(#${gid}-bg)`" />
    <rect x="8.6" y="6.8" width="3.8" height="18.4" rx="1.3" fill="#fff" />
    <rect x="19.6" y="6.8" width="3.8" height="18.4" rx="1.3" fill="#fff" />
    <rect x="12.4" y="14.2" width="7.2" height="3.6" rx="1.3" fill="#fff" />
    <circle cx="25.6" cy="6.4" r="2.2" fill="#ffd43b" />
  </svg>
</template>

<script setup>
import { useId } from 'vue'

defineProps({ size: { type: Number, default: 32 } })

// 同一页面可能有多个 Logo（其中一个被隐藏时共享的渐变会失效），每个实例使用独立的渐变 id
const gid = `app-logo-${useId()}`
</script>
