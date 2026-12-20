<template>
  <span class="clay-seal-wrap" :style="{ width: `${size}px`, height: `${size}px` }">
    <svg
      :width="size"
      :height="size"
      viewBox="0 0 48 48"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="clayCoral" x1="6" y1="4" x2="42" y2="44" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#F69674" />
          <stop offset="55%" stop-color="#E4714C" />
          <stop offset="100%" stop-color="#CC5532" />
        </linearGradient>
        <linearGradient id="clayGloss" x1="12" y1="6" x2="26" y2="24" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#FFFFFF" stop-opacity="0.52" />
          <stop offset="100%" stop-color="#FFFFFF" stop-opacity="0" />
        </linearGradient>
      </defs>
      <!-- Soft bottom tactile shadow -->
      <rect x="5" y="7" width="38" height="38" rx="13" fill="#B54928" fill-opacity="0.28" />
      <!-- Plush clay pillow body -->
      <rect x="4" y="4" width="38" height="38" rx="13" fill="url(#clayCoral)" />
      <!-- Soft inner specular gloss -->
      <rect x="7" y="7" width="32" height="16" rx="9" fill="url(#clayGloss)" />
      <!-- Cute rounded compliance shield-book -->
      <path
        d="M23 13.5C19.5 15.2 16.2 15.8 14.5 16V23.4C14.5 28.4 18.2 32.1 23 34C27.8 32.1 31.5 28.4 31.5 23.4V16C29.8 15.8 26.5 15.2 23 13.5Z"
        fill="#FFFBF4"
        fill-opacity="0.95"
      />
      <!-- Mint verified checkmark inside shield -->
      <path
        d="M19.2 23.5L22 26.3L27.2 20.6"
        stroke="#1F825A"
        stroke-width="2.6"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
      <!-- Playful golden sparkle star -->
      <path
        d="M39.5 6.5L40.6 9.4L43.5 10.5L40.6 11.6L39.5 14.5L38.4 11.6L35.5 10.5L38.4 9.4L39.5 6.5Z"
        fill="#F7C948"
      />
    </svg>
  </span>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ size?: number; variant?: 'dark' | 'light' }>(), {
  size: 40,
  variant: 'light'
})
</script>

<style scoped>
.clay-seal-wrap {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transform: rotate(-4deg);
  transition: transform 280ms cubic-bezier(0.34, 1.56, 0.64, 1);
  filter: drop-shadow(0 4px 8px rgba(204, 85, 50, 0.22));
}

.clay-seal-wrap:hover {
  transform: rotate(0deg) scale(1.06);
}
</style>
