import { defineStore } from 'pinia'
import { ref } from 'vue'

export type ThemeMode = 'clean' | 'dark' | 'storybook'

const STORAGE_KEY = 'govrag_ui_theme'
const VALID_MODES: ThemeMode[] = ['clean', 'dark', 'storybook']

function readStoredTheme(): ThemeMode {
  try {
    const saved = localStorage.getItem(STORAGE_KEY) as ThemeMode | null
    if (saved && VALID_MODES.includes(saved)) {
      return saved
    }
  } catch {
    // ignore storage restrictions
  }
  return 'clean'
}

export function applyThemeToDom(mode: ThemeMode) {
  const root = document.documentElement
  root.setAttribute('data-theme', mode)
  root.classList.toggle('dark', mode === 'dark')
}

export function initTheme() {
  const mode = readStoredTheme()
  applyThemeToDom(mode)
  return mode
}

export const useThemeStore = defineStore('theme', () => {
  const mode = ref<ThemeMode>(readStoredTheme())

  function setTheme(next: ThemeMode) {
    mode.value = next
    applyThemeToDom(next)
    try {
      localStorage.setItem(STORAGE_KEY, next)
    } catch {
      // ignore storage errors
    }
  }

  return {
    mode,
    setTheme
  }
})
