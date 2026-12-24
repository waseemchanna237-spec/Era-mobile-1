import { useEffect, useRef, useState } from 'react'
import { Era, loadKeys, loadIdentity, type Status } from './era'

const DOCK = [['TradingView', 'https://www.tradingview.com/chart/'], ['YouTube', 'https://youtube.com'], ['Google', 'https://google.com'], ['WhatsApp', 'https://web.whatsapp.com']]

export default function App() {
  const [status, setStatus] = useState<Status>('OFFLINE')
  const [logs, setLogs] = useState<string[]>(['[SYS] Core Initialized'])
  const [slot, setSlot] = useState([1, loadKeys().length])
  const [ms, setMs] = useState<number>()
  const [now, setNow] = useState(new Date())
  const [battery, setBattery] = useState('n/a')
  const [link, setLink] = useState('')
  const [reminder, setReminder] = useState('')
  const [muted, setMuted] = useState(false)
  const [settings, setSettings] = useState(!loadKeys().length)
  const [keys, setKeys] = useState(() => [0, 1, 2, 3].map((i) => loadKeys()[i] || ''))
  const [identity, setIdentity] = useState(loadIdentity)
  const [title, setTitle] = useState(() => loadIdentity().name)
  const canvas = useRef<HTMLCanvasElement>(null)
  const term = useRef<HTMLDivElement>(null)
  const log = (m: string) => setLogs((l) => [...l.slice(-60), m])
  const [era] = useState(() => new Era({ status: setStatus, log, slot: (i, n) => setSlot([i, n]), latency: setMs, link: setLink, alert: setReminder }))
  const live = status !== 'OFFLINE'

  useEffect(() => {
    const t = setInterval(() => setNow(new Date()), 1000)
    ;(navigator as any).getBattery?.().then((b: any) => {
      const u = () => setBattery(Math.round(b.level * 100) + '%' + (b.charging ? ' ⚡' : ''))
      u(); b.onlevelchange = u; b.onchargingchange = u
    })
    return () => { clearInterval(t); era.stop() }
  }, [era])

  useEffect(() => { term.current?.scrollTo(0, term.current.scrollHeight) }, [logs])

  useEffect(() => {
    const g = canvas.current!.getContext('2d')!
    const data = new Uint8Array(64)
    let id = 0, last = 0
    const draw = (t: number) => {
      id = requestAnimationFrame(draw)
      if (t - last < 33) return // 30fps: sasta phone bhi smooth
      last = t
      const speaking = era.outAn && status === 'SPEAKING'
      const an = speaking ? era.outAn : era.micAn
      data.fill(0); an?.getByteFrequencyData(data)
      const color = speaking ? '#2de39a' : '#35d8ff'
      g.clearRect(0, 0, 320, 320)
      g.strokeStyle = color; g.lineWidth = 4; g.lineCap = 'round'
      for (let i = 0; i < 72; i++) {
        const a = (i / 72) * Math.PI * 2 - Math.PI / 2
        const v = data[(i < 36 ? i : 71 - i) % 48] / 255
        const r = 96, len = 5 + v * 52
        g.globalAlpha = 0.35 + v * 0.65
        g.beginPath()
        g.moveTo(160 + Math.cos(a) * r, 160 + Math.sin(a) * r)
        g.lineTo(160 + Math.cos(a) * (r + len), 160 + Math.sin(a) * (r + len))
        g.stroke()
      }
      g.globalAlpha = 1; g.lineWidth = 2
      g.beginPath(); g.arc(160, 160, 86, 0, Math.PI * 2); g.stroke()
    }
    id = requestAnimationFrame(draw)
    return () => cancelAnimationFrame(id)
  }, [era, status])

  const toggle = () => {
    if (live) { era.stop(); setMuted(false); return }
    era.start().catch((e) => { log('[ERR] ' + e.message); if (!loadKeys().length) setSettings(true) })
  }
  const save = () => {
    const k = keys.map((x) => x.trim()).filter(Boolean)
    localStorage.setItem('era_keys', JSON.stringify(k))
    localStorage.setItem('era_identity', JSON.stringify(identity))
    const id = loadIdentity(); setIdentity(id); setTitle(id.name)
    setSlot([1, k.length]); setSettings(false); log(`[KEY] ${k.length} key(s) saved`)
    if (live) { era.stop(); setMuted(false) }
  }

  return (
    <main className="mx-auto flex h-dvh max-w-md flex-col gap-2 p-3 pb-[max(12px,env(safe-area-inset-bottom))]">
      <header className="panel flex justify-between p-3 text-xs text-[#7f93ad]">
        <div>
          <div className="text-2xl font-semibold tabular-nums text-[#e8f1ff]">{now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}</div>
          {now.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })}
        </div>
        <div className="text-right">
          <div>Battery {battery}</div>
          <div>Link {navigator.onLine ? (ms ? ms + ' ms' : 'ready') : 'offline'}</div>
          <div className="text-[#35d8ff]">{slot[1] ? `KEY ${slot[0]}/${slot[1]} ACTIVE` : 'NO KEY'}</div>
        </div>
      </header>

      <section className="flex min-h-0 flex-1 flex-col items-center justify-center gap-2">
        <div className="flex w-full items-center justify-between">
          <b className="text-xl tracking-widest text-[#35d8ff]">{title} ♥</b>
          <span className="panel px-3 py-1 text-xs" style={{ color: live ? '#2de39a' : '#7f93ad' }}>{status}</span>
        </div>
        <div className="relative flex min-h-0 flex-1 items-center justify-center">
          <canvas ref={canvas} width={320} height={320} className="aspect-square max-h-full w-72" />
          <button onClick={toggle} className="absolute h-28 w-28 rounded-full border-2 border-[#35d8ff] bg-[#0f2236] text-lg font-bold shadow-[0_0_30px_#35d8ff66]">{live ? 'Stop' : 'Start'}</button>
        </div>
        <div className="flex gap-2 text-sm">
          <button disabled={!live} onClick={() => { era.mute(!muted); setMuted(!muted) }} className="panel px-5 py-2 disabled:opacity-40">{muted ? 'Unmute' : 'Mute'}</button>
          <button onClick={() => setSettings(true)} className="panel px-5 py-2">⚙ Settings</button>
        </div>
      </section>

      {reminder && <button onClick={() => setReminder('')} className="animate-pulse rounded-lg bg-[#f5c542] p-3 font-semibold text-black">⏰ {reminder} (band karne ke liye tap)</button>}
      {link && <a href={link} target="_blank" rel="noopener noreferrer" onClick={() => setLink('')} className="truncate rounded-lg bg-[#2de39a] p-3 text-center font-semibold text-black">Open {link}</a>}

      <nav className="grid grid-cols-4 gap-2">
        {DOCK.map(([n, u]) => <a key={n} href={u} target="_blank" rel="noopener noreferrer" onClick={() => log('[TOOL] Quick launch ' + n)} className="panel py-3 text-center text-[11px]">{n}</a>)}
      </nav>

      <div ref={term} className="panel h-28 shrink-0 overflow-y-auto p-2 font-mono text-[11px] text-[#2de39a]">
        {logs.map((l, i) => <div key={i}>{l}</div>)}
      </div>

      {settings && (
        <div className="fixed inset-0 z-10 flex items-center justify-center bg-black/80 p-4">
          <div className="panel flex max-h-full w-full max-w-sm flex-col gap-2 overflow-y-auto p-4">
            <h2 className="font-semibold">Identity & Character</h2>
            <label className="text-xs text-[#7f93ad]">Assistant Name</label>
            <input value={identity.name} placeholder="Zoya" onChange={(e) => setIdentity({ ...identity, name: e.target.value })} className="rounded border border-[#17344f] bg-[#040a14] p-2 text-sm" />
            <label className="text-xs text-[#7f93ad]">Your Name</label>
            <input value={identity.user} placeholder="Aap ka naam" onChange={(e) => setIdentity({ ...identity, user: e.target.value })} className="rounded border border-[#17344f] bg-[#040a14] p-2 text-sm" />
            <label className="text-xs text-[#7f93ad]">Character & Behavior</label>
            <textarea rows={5} value={identity.character} placeholder="Wo kaise baat kare? Lahja, andaaz..." onChange={(e) => setIdentity({ ...identity, character: e.target.value })} className="shrink-0 rounded border border-[#17344f] bg-[#040a14] p-2 text-sm" />
            <h2 className="font-semibold">Gemini API keys</h2>
            <p className="text-xs text-[#7f93ad]">Keys sirf is phone ke browser mein save hoti hain.</p>
            {keys.map((k, i) => <input key={i} type="password" value={k} placeholder={`Key ${i + 1}`} autoComplete="off" onChange={(e) => setKeys(keys.map((x, j) => (j === i ? e.target.value : x)))} className="rounded border border-[#17344f] bg-[#040a14] p-2 text-sm" />)}
            <button onClick={save} className="rounded bg-[#35d8ff] p-2 font-semibold text-black">Save</button>
            <button onClick={() => { localStorage.removeItem('era_facts'); log('[SYS] Yaadein mita di') }} className="panel p-2 text-sm">{title} ki yaadein mitayein</button>
            <button onClick={() => setSettings(false)} className="p-2 text-sm">Close</button>
          </div>
        </div>
      )}
    </main>
  )
}
