<template>
  <span
    class="brand-seal-wrap"
    :class="`seal-${theme.mode}`"
    :style="{ width: `${size}px`, height: `${size}px` }"
  >
    <svg
      :width="size"
      :height="size"
      viewBox="0 0 48 48"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <defs>
        <linearGradient :id="gradId" x1="6" y1="4" x2="42" y2="44" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.top" />
          <stop offset="100%" :stop-color="palette.bottom" />
        </linearGradient>
        <linearGradient :id="glossId" x1="12" y1="6" x2="26" y2="24" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#FFFFFF" stop-opacity="0.38" />
          <stop offset="100%" stop-color="#FFFFFF" stop-opacity="0" />
        </linearGradient>
      </defs>
      <!-- Soft bottom shadow for storybook mode -->
      <rect
        v-if="theme.mode === 'storybook'"
        x="5"
        y="7"
        width="38"
        height="38"
        rx="13"
        fill="#B54928"
        fill-opacity="0.26"
      />
      <!-- Main emblem pillow / rounded square -->
      <rect x="4" y="4" width="38" height="38" :rx="theme.mode === 'storybook' ? 13 : 11" :fill="`url(#${gradId})`" />
      <rect x="7" y="7" width="32" height="15" rx="8" :fill="`url(#${glossId})`" />
      <!-- Compliance shield -->
      <path
        d="M23 13.5C19.5 15.2 16.2 15.8 14.5 16V23.4C14.5 28.4 18.2 32.1 23 34C27.8 32.1 31.5 28.4 31.5 23.4V16C29.8 15.8 26.5 15.2 23 13.5Z"
        fill="#FFFFFF"
        fill-opacity="0.94"
      />
      <!-- Verified check -->
      <path
        d="M19.2 23.5L22 26.3L27.2 20.6"
        :stroke="palette.check"
        stroke-width="2.6"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
      <!-- Sparkle star in storybook mode -->
      <path
        v-if="theme.mode === 'storybook'"
        d="M39.5 6.5L40.6 9.4L43.5 10.5L40.6 11.6L39.5 14.5L38.4 11.6L35.5 10.5L38.4 9.4L39.5 6.5Z"
        fill="#F7C948"
      />
    </svg>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useThemeStore } from '@/stores/theme'

withDefaults(defineProps<{ size?: number; variant?: 'dark' | 'light' }>(), {
  size: 40,
  variant: 'light'
})

const theme = useThemeStore()
const uid = Math.random().toString(36).slice(2, 8)
const gradId = `sealGrad-${uid}`
const glossId = `sealGloss-${uid}`

const palette = computed(() => {
  if (theme.mode === 'storybook') {
    return { top: '#F69674', bottom: '#CC5532', check: '#1F825A' }
  }
  if (theme.mode === 'dark') {
    return { top: '#6AA0DF', bottom: '#3B669C', check: '#1E5B45' }
  }
  return { top: '#355D91', bottom: '#1E3A63', check: '#166F4C' }
})
</script>

<style scoped>
.brand-seal-wrap {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: transform 240ms var(--ease-spring);
}

.seal-storybook {
  transform: rotate(-4deg);
  filter: drop-shadow(0 4px 8px rgba(204, 85, 50, 0.22));
}

.seal-storybook:hover {
  transform: rotate(0deg) scale(1.06);
}

.seal-clean:hover,
.seal-dark:hover {
  transform: scale(1.04);
}
</style>
