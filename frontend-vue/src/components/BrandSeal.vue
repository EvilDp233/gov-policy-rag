<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 40 40"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    aria-hidden="true"
  >
    <!-- Octagonal archival seal frame -->
    <path
      d="M12.5 3.5H27.5L36.5 12.5V27.5L27.5 36.5H12.5L3.5 27.5V12.5L12.5 3.5Z"
      :fill="variant === 'dark' ? '#192638' : '#111A26'"
      :stroke="variant === 'dark' ? 'rgba(235,228,214,0.28)' : '#1B365D'"
      stroke-width="1.5"
    />
    <!-- Inner architectural ledger border -->
    <path
      d="M14 7.5H26L32.5 14V26L26 32.5H14L7.5 26V14L14 7.5Z"
      stroke="rgba(235,228,214,0.22)"
      stroke-width="1"
    />
    <!-- Signature Cinnabar Red-Header Twin Bars -->
    <rect x="11.5" y="13" width="17" height="2.4" rx="0.8" fill="#C42B1C" />
    <rect x="11.5" y="17" width="17" height="1" rx="0.5" fill="#C42B1C" fill-opacity="0.72" />
    <!-- Verified Clause Columns & Check Seal -->
    <path
      d="M12.5 22.5H21.5M12.5 26.5H19"
      stroke="#EBE8DF"
      stroke-width="1.6"
      stroke-linecap="round"
    />
    <path
      d="M22.5 25.5L25 28L29.5 22.5"
      stroke="#5EEAD4"
      stroke-width="1.8"
      stroke-linecap="round"
      stroke-linejoin="round"
    />
  </svg>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ size?: number; variant?: 'dark' | 'light' }>(), {
  size: 36,
  variant: 'dark'
})
</script>
