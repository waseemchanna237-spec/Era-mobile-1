import { createRoot } from 'react-dom/client'
import './style.css'
import Account from './Account'

const root = document.getElementById('root')!
// khaali screen ki jagah asli error dikhao (data delete nahi hota)
const show = (e: unknown) => {
  const p = document.createElement('pre')
  p.style.cssText = 'white-space:pre-wrap;padding:40px 16px;color:#ff8a95;font-size:13px'
  p.textContent = 'ERA error:\n' + (e instanceof Error ? e.message + '\n' + e.stack : String(e))
  document.body.prepend(p)
}
addEventListener('error', (e) => show(e.error || e.message))
addEventListener('unhandledrejection', (e) => console.warn(e.reason))
import('./App').then(({ default: App }) => createRoot(root).render(<Account><App /></Account>)).catch(show)
