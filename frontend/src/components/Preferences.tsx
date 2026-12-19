import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { Moon, Sun } from 'lucide-react'

export type Theme = 'system' | 'light' | 'dark'
const defaults = { theme: 'system' as Theme, reduce: false }
const storage = 'premisefold.display.v1'
function read() {
  try {
    const data = JSON.parse(localStorage.getItem(storage) ?? 'null')
    if (data && ['light', 'dark', 'system'].includes(data.theme) && typeof data.reduce === 'boolean')
      return { theme: data.theme as Theme, reduce: data.reduce as boolean }
  } catch {
    /* Storage may be off in a private window. */
  }
  return defaults
}
function useMedia(query: string) {
  const [matches, set] = useState(() => matchMedia(query).matches)
  useEffect(() => {
    const media = matchMedia(query)
    const update = () => set(media.matches)
    media.addEventListener('change', update)
    return () => media.removeEventListener('change', update)
  }, [query])
  return matches
}
function useDisplay() {
  const [options, set] = useState(read)
  const [temporary, setTemporary] = useState(false)
  const systemDark = useMedia('(prefers-color-scheme: dark)')
  const systemReduced = useMedia('(prefers-reduced-motion: reduce)')
  const dark = options.theme === 'system' ? systemDark : options.theme === 'dark'
  const reduced = options.reduce || systemReduced
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light'
    document.documentElement.dataset.motion = reduced ? 'reduce' : 'normal'
  }, [dark, reduced])
  function update(change: Partial<typeof defaults> | null) {
    const next = change ? { ...options, ...change } : defaults
    set(next)
    try {
      if (change) localStorage.setItem(storage, JSON.stringify(next))
      else localStorage.removeItem(storage)
      setTemporary(false)
    } catch {
      setTemporary(true)
    }
  }
  return { options, dark, reduced, systemReduced, temporary, update }
}
const Display = createContext<ReturnType<typeof useDisplay> | null>(null)
export function Preferences({ children }: { children: ReactNode }) {
  return <Display.Provider value={useDisplay()}>{children}</Display.Provider>
}
export function usePreferences() {
  return useContext(Display)!
}
export function ThemeToggle() {
  const { dark, update } = usePreferences()
  const label = dark ? 'Switch to light mode' : 'Switch to dark mode'
  return (
    <button
      type="button"
      className="icon-btn"
      aria-label={label}
      title={label}
      onClick={() => update({ theme: dark ? 'light' : 'dark' })}
    >
      {dark ? <Sun /> : <Moon />}
    </button>
  )
}
