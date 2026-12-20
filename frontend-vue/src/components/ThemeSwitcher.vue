<template>
  <div class="theme-switcher" role="radiogroup" aria-label="界面主题切换">
    <button
      v-for="opt in options"
      :key="opt.value"
      type="button"
      role="radio"
      :aria-checked="theme.mode === opt.value"
      class="theme-opt"
      :class="{ active: theme.mode === opt.value }"
      :title="opt.tip"
      @click="theme.setTheme(opt.value)"
    >
      <!-- Sun icon for clean light -->
      <svg
        v-if="opt.value === 'clean'"
        class="t-ico"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.9"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
      </svg>
      <!-- Moon icon for eye-care dark -->
      <svg
        v-else-if="opt.value === 'dark'"
        class="t-ico"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.9"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
      </svg>
      <!-- Palette / Sparkle icon for storybook pastel -->
      <svg
        v-else
        class="t-ico"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.9"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <circle cx="13.5" cy="6.5" r="1" fill="currentColor" />
        <circle cx="17.5" cy="10.5" r="1" fill="currentColor" />
        <circle cx="8.5" cy="7.5" r="1" fill="currentColor" />
        <circle cx="6.5" cy="12.5" r="1" fill="currentColor" />
        <path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.93 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c3.31 0 6-2.69 6-6 0-4.96-4.49-9-10-9z" />
      </svg>
      <span class="t-label">{{ opt.label }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { useThemeStore, type ThemeMode } from '@/stores/theme'

const theme = useThemeStore()

const options: Array<{ value: ThemeMode; label: string; tip: string }> = [
  { value: 'clean', label: '浅色', tip: '素雅极简浅色模式（适合日常办公与正式演示）' },
  { value: 'dark', label: '深色', tip: '低蓝光护眼深色模式（适合长时间阅读与夜间使用）' },
  { value: 'storybook', label: '绘本', tip: '暖蜜桃奶油绘本色彩风（柔和圆润手账体验）' }
]
</script>

<style scoped>
.theme-switcher {
  display: inline-flex;
  align-items: center;
  padding: 3px;
  gap: 2px;
  background: var(--bg-recessed);
  border: 1px solid var(--border-caramel);
  border-radius: var(--radius-pill);
  flex-shrink: 0;
}

.theme-opt {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--ink-secondary);
  font-family: inherit;
  font-size: 12px;
  font-weight: 600;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 160ms ease, color 160ms ease, box-shadow 160ms ease, border-color 160ms ease;
}

.theme-opt:hover {
  color: var(--ink-primary);
}

.theme-opt.active {
  background: var(--bg-surface);
  color: var(--coral);
  border-color: var(--border-caramel);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}

.t-ico {
  width: 13px;
  height: 13px;
  flex-shrink: 0;
}

.t-label {
  line-height: 1.2;
}
</style>
