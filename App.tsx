import { useEffect, useRef, useState } from 'react'
import { Era, loadKeys, loadCharacter, loadMemories, saveMemories, addMemory, compose, type Status } from './era'
import avatar from './avatar.jpg'
import { EraControl, isAndroid } from './control'
import { Capacitor } from '@capacitor/core'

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
  const [written, setWritten] = useState('')
  const [topic, setTopic] = useState('')
  const [writing, setWriting] = useState(false)
  const [saved, setSaved] = useState<string[]>(() => { try { return JSON.parse(localStorage.getItem('era_notes') || '[]') } catch { return [] } })
  const [muted, setMuted] = useState(false)
  const [settings, setSettings] = useState(!loadKeys().length)
  const [modal, setModal] = useState<'' | 'character' | 'memory'>('')
  const [ch, setCh] = useState(loadCharacter)
  const [draft, setDraft] = useState(ch)
  const [groq, setGroq] = useState(() => localStorage.getItem('era_groq') || '')
  const [pin, setPin] = useState(() => localStorage.getItem('era_pin') || '')
  const [locked, setLocked] = useState(!!pin)
  const [entry, setEntry] = useState('')
  const [note, setNote] = useState('')
  const [menu, setMenu] = useState(false)
  const [keys, setKeys] = useState(() => [0, 1, 2, 3].map((i) => loadKeys()[i] || ''))
  const [access, setAccess] = useState(false)
  const [perm, setPerm] = useState({ overlay: false, mic: false, notifications: false })
  const [pic, setPic] = useState('')
  const onBubble = useRef<(a: string) => void>(() => {})
  const canvas = useRef<HTMLCanvasElement>(null)
  const term = useRef<HTMLDivElement>(null)
  const log = (m: string) => setLogs((l) => [...l.slice(-60), m])
  const [era] = useState(() => new Era({ status: setStatus, log, slot: (i, n) => setSlot([i, n]), latency: setMs, link: setLink, alert: setReminder, write: setWritten }))
  const live = status !== 'OFFLINE'

  useEffect(() => {
    const t = setInterval(() => setNow(new Date()), 1000)
    ;(navigator as any).getBattery?.().then((b: any) => {
      const u = () => setBattery(Math.round(b.level * 100) + '%' + (b.charging ? ' ⚡' : ''))
      u(); b.onlevelchange = u; b.onchargingchange = u
    })
    return () => { clearInterval(t); era.stop() }
  }, [era])

  useEffect(() => {
    if (!isAndroid) return
    // settings se wapas aane par status taza ho jaye
    const check = () => { EraControl.status().then((s) => { setAccess(s.accessibility); setPerm(s) }).catch(() => setAccess(false)) }
    check()
    const t = setInterval(check, 2000)
    return () => clearInterval(t)
  }, [])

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
      g.clearRect(0, 0, 320, 120)
      g.fillStyle = g.shadowColor = '#00e5ff'; g.shadowBlur = 8
      for (let i = 0; i < 23; i++) {
        const d = Math.abs(i - 11)
        const base = (1 - d / 13) * (i % 2 ? 55 : 90)
        const h = an ? 6 + (data[d * 2] / 255) * 108 : base
        g.beginPath(); g.roundRect(i * 13.6 + 7, 60 - h / 2, 7, h, 4); g.fill()
      }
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
    localStorage.setItem('era_groq', groq.trim())
    localStorage.setItem('era_pin', pin)
    setSlot([1, k.length]); setSettings(false); log(`[KEY] ${k.length} key(s) saved`)
    if (live) { era.stop(); setMuted(false) }
  }

  const mic = () => {
    if (!live) return toggle()
    era.mute(!muted); setMuted(!muted)
  }
  onBubble.current = (action) => {
    if (action === 'tap') mic()
    else { era.stop(); setMuted(false) }
  }
  useEffect(() => {
    if (!isAndroid) return
    const sub = EraControl.addListener('bubble', (e) => onBubble.current(e.action))
    return () => { sub.then((s) => s.remove()) }
  }, [])
  useEffect(() => {
    if (!isAndroid) return
    const sub = EraControl.addListener('sms', (s) => { setReminder(`SMS ${s.sender}: ${s.body}`); log(`[SMS] ${s.sender}`) })
    return () => { sub.then((x) => x.remove()) }
  }, [])
  const sendPicture = async (file?: File) => {
    if (!file) return
    try {
      const img = await createImageBitmap(file)
      const k = Math.min(1, 1024 / Math.max(img.width, img.height))
      const c = document.createElement('canvas')
      c.width = img.width * k; c.height = img.height * k
      c.getContext('2d')!.drawImage(img, 0, 0, c.width, c.height)
      await era.showPicture(c.toDataURL('image/jpeg', 0.8).split(',')[1])
      log('[PIC] Picture bheji')
    } catch (err) { setReminder(err instanceof Error ? err.message : 'Picture nahi bheji ja saki') }
  }
  const download = async () => {
    if (isAndroid) { setReminder((await EraControl.saveText({ text: written })).message); return }
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob([written], { type: 'text/plain' })); a.download = 'era.txt'; a.click()
  }
  const write = async (kind: 'notes' | 'slides') => {
    if (!topic.trim() || writing) return
    setWriting(true)
    try { setWritten(await compose(topic.trim(), kind)) } catch (err) { setReminder(err instanceof Error ? err.message : 'Error') }
    setWriting(false)
  }
  const keep = (list: string[]) => {
    try { localStorage.setItem('era_notes', JSON.stringify(list)); setSaved(list) } catch { setReminder('Phone mein save nahi hua') }
  }
  // bubble ke liye chhoti tasveer
  useEffect(() => {
    const img = new Image()
    img.onload = () => {
      const c = document.createElement('canvas'); c.width = 192; c.height = 192 * img.height / img.width
      c.getContext('2d')!.drawImage(img, 0, 0, c.width, c.height)
      setPic(c.toDataURL('image/jpeg', 0.85))
    }
    img.src = ch.avatar || avatar
  }, [ch.avatar])
  useEffect(() => {
    if (!isAndroid) return
    if (status === 'OFFLINE') EraControl.bubble({ on: false }).catch(() => {})
    else if (era.micAn) EraControl.bubble({ on: true, muted, image: pic }).catch((e) => log('[ERR] Bubble: ' + e.message))
  }, [status, muted, pic, perm.overlay])
  const saveCharacter = () => {
    const c = { ...draft, name: draft.name.trim() || 'Zoya', user: draft.user.trim() }
    try { localStorage.setItem('era_character', JSON.stringify(c)) } catch { return log('[ERR] Image bohat bari hai') }
    setCh(c); setModal(''); log(`[SYS] Character: ${c.name}`)
    if (live) { era.stop(); setMuted(false) }
  }
  const upload = (file?: File) => {
    if (!file) return
    const img = new Image()
    img.onload = () => {
      const k = Math.min(1, 512 / Math.max(img.width, img.height))
      const c = document.createElement('canvas'); c.width = img.width * k; c.height = img.height * k
      c.getContext('2d')!.drawImage(img, 0, 0, c.width, c.height)
      setDraft((d) => ({ ...d, avatar: c.toDataURL('image/jpeg', 0.8) }))
      URL.revokeObjectURL(img.src)
    }
    img.src = URL.createObjectURL(file)
  }

  const memories = loadMemories()
  const time = now.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' })
  const badge = (ok: boolean, text: string) => <span className="flex items-center gap-1"><i className={`h-2 w-2 rounded-full ${ok ? 'bg-[#2de39a] shadow-[0_0_8px_#2de39a]' : 'bg-[#7f93ad]'}`} />{text}</span>
  const rows = [
    ['Awaaz', live ? 'chal rahi hai' : 'band hai', live ? '#2de39a' : '#ff5c6c'],
    ['Yaaddasht', `${memories.length} baatein`, '#e8f1ff'],
    ['Mobile-control', access ? 'tayyar' : 'ijazat do', access ? '#2de39a' : '#f5c542'],
    ['Screen dekhna', 'nahi hai', '#f5c542'],
    ['Password lock', pin ? 'laga hua' : 'nahi laga', '#f5c542'],
  ]
  const field = 'w-full rounded border border-[#17344f] bg-[#040a14] p-2 text-sm'
  const main = 'rounded bg-[#00e5ff] p-2 font-semibold text-black'
  const sheet = (title: string, close: () => void, body: React.ReactNode) => (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-black/80 p-4">
      <div className="panel flex max-h-full w-full max-w-sm flex-col gap-2 overflow-y-auto p-4">
        <h2 className="font-semibold">{title}</h2>{body}
        <button onClick={close} className="p-2 text-sm">Close</button>
      </div>
    </div>
  )

  if (locked) return (
    <main className="mx-auto flex h-dvh max-w-xs flex-col justify-center gap-3 p-4 text-center">
      <h1 className="text-2xl text-[#00e5ff]">{ch.name} ❤️</h1>
      <input type="password" inputMode="numeric" placeholder="PIN" value={entry} onChange={(e) => { setEntry(e.target.value); if (e.target.value === pin) setLocked(false) }} className={field} />
    </main>
  )

  const icon = (d: string, cls = 'h-5 w-5') => <svg viewBox="0 0 24 24" className={`${cls} shrink-0 text-[#00e5ff]`} fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><path d={d} /></svg>
  const GEAR = 'M12 8a4 4 0 100 8 4 4 0 000-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2'
  const CAL = 'M4 6h16v15H4zM4 11h16M8 3v5M16 3v5'
  const buttons = [
    ['Setting', 'M12 4a4 4 0 100 8 4 4 0 000-8zM4 21c0-8 16-8 16 0z', () => setSettings(true)],
    ['Character', 'M12 5C9 2 5 4 6 8c-4 1-3 7 0 8 0 4 4 5 6 3 2 2 6 1 6-3 3-1 4-7 0-8 1-4-3-6-6-3zM12 5v14', () => { setDraft(ch); setModal('character') }],
    ['Yadasat', 'M4 6c0-4 16-4 16 0s-16 4-16 0v12c0 4 16 4 16 0V6M4 12c0 4 16 4 16 0', () => setModal('memory')],
  ] as const

  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col gap-2.5 p-2" style={Capacitor.isNativePlatform() ? { paddingTop: 'max(env(safe-area-inset-top), 2.25rem)', paddingBottom: 'max(env(safe-area-inset-bottom), 3.25rem)' } : undefined}>
      <header className="flex items-center justify-between gap-1 text-[9px]">
        <div className="flex min-w-0 items-center gap-2">
          <button aria-label="Menu" onClick={() => setMenu(!menu)}>{icon('M3 6h18M3 12h18M3 18h18', 'h-6 w-6')}</button>
          <b className="max-w-28 truncate text-xl tracking-[.2em] text-[#00e5ff] [text-shadow:0_0_10px_#00e5ff]">{ch.name}</b>
          <span className="text-lg text-[#e06bff] [text-shadow:0_0_10px_#e06bff]">♥</span>
        </div>
        <div className="flex flex-wrap justify-center gap-x-2">{badge(!!localStorage.getItem('era_groq'), 'Groq tayyar')}{badge(live && !!era.micAn && !muted, 'Mic tayyar')}</div>
        <span className="neon !rounded-full whitespace-nowrap px-2 py-1 text-[11px] font-semibold tabular-nums">{time}</span>
      </header>

      {menu && <div className="neon flex flex-col gap-2 p-2">
        <nav className="grid grid-cols-4 gap-1">
          {DOCK.map(([n, u]) => <a key={n} href={u} target="_blank" rel="noopener noreferrer" className="neon py-2 text-center text-[10px]">{n}</a>)}
        </nav>
        <div className="text-[11px]">{status} · Battery {battery}{ms ? ` · ${ms} ms` : ''} · {slot[1] ? `KEY ${slot[0]}/${slot[1]}` : 'NO KEY'}</div>
        <div ref={(el) => { el?.scrollTo(0, el.scrollHeight) }} className="h-24 overflow-y-auto font-mono text-[10px] text-[#2de39a]">{logs.map((l, i) => <div key={i}>{l}</div>)}</div>
      </div>}

      <div className="flex flex-1 gap-2.5">
        <section className="neon flex w-[36%] flex-col justify-between gap-2 p-2 text-[10px]">
          <h2 className="flex items-center gap-2 text-sm font-bold text-[#00e5ff]">{icon(GEAR)}SYSTEM</h2>
          <svg viewBox="0 0 100 100" className="mx-auto w-4/5 drop-shadow-[0_0_6px_#00e5ff]" fill="none" stroke="#00e5ff" strokeWidth="1.5">
            <circle cx="50" cy="50" r="46" /><ellipse cx="50" cy="50" rx="30" ry="46" /><ellipse cx="50" cy="50" rx="12" ry="46" /><path d="M4 50H96M50 4V96M11 25H89M11 75H89" />
            <g fill="#2de39a" stroke="none"><circle cx="31" cy="58" r="3.5" /><circle cx="65" cy="39" r="3.5" /><circle cx="54" cy="73" r="3.5" /></g>
          </svg>
          <div className="flex flex-col gap-2 border-y border-[#00e5ff55] py-2">
            {rows.map(([k, v, c]) => <div key={k} className="flex flex-wrap justify-between gap-x-1"><span>{k}</span><span className="font-semibold" style={{ color: c }}>{v}</span></div>)}
          </div>
          <div>
            <div className="flex items-center gap-2 text-sm font-bold text-[#00e5ff]">{icon(CAL)}AAJ</div>
            <div className="my-1 whitespace-nowrap text-xl font-semibold tabular-nums">{time}</div>
            <div className="flex items-center gap-1">{icon(CAL, 'h-4 w-4')}<span>{['Itwaar', 'Peer', 'Mangal', 'Budh', 'Jumeraat', 'Jumma', 'Hafta'][now.getDay()]},<br />{now.toLocaleDateString('en-GB', { day: 'numeric', month: 'long' })}</span></div>
          </div>
        </section>

        <section className="flex min-w-0 flex-1 flex-col gap-2">
          <div className="neon relative aspect-[480/596] w-full shrink-0 overflow-hidden">
            <img src={ch.avatar || avatar} alt={ch.name} className="absolute inset-0 h-full w-full object-cover" />
          </div>
          {buttons.map(([n, d, f]) =>
            <button key={n} onClick={f} className="neon flex flex-1 items-center gap-4 px-5 py-2.5 text-lg font-semibold">{icon(d, 'h-7 w-7')}{n}</button>)}
        </section>
      </div>

      {reminder && <button onClick={() => setReminder('')} className="rounded-lg bg-[#f5c542] p-3 font-semibold text-black">⏰ {reminder}</button>}
      <label className="neon flex justify-center p-2 font-semibold">📷 Picture bhejein
        <input type="file" accept="image/*" className="hidden" onChange={(e) => { void sendPicture(e.target.files?.[0]); e.target.value = '' }} /></label>
      <div className="panel flex flex-col gap-2 p-3">
        <textarea rows={2} value={topic} onChange={(e) => setTopic(e.target.value)} placeholder="Topic likhein..." className="w-full rounded bg-transparent p-1 text-sm" />
        <div className="flex justify-around font-semibold">
          <button disabled={writing} onClick={() => void write('notes')}>{writing ? 'Likh rahi hoon...' : 'Likho'}</button>
          <button disabled={writing} onClick={() => void write('slides')}>Presentation</button>
        </div>
        {saved.length > 0 && <details><summary className="text-sm">Save ki hui ({saved.length})</summary>
          {saved.map((t, i) => <div key={i} className="flex justify-between gap-2 py-1 text-sm">
            <button className="truncate text-left" onClick={() => setWritten(t)}>{t.slice(0, 40)}</button>
            <button aria-label="Delete" onClick={() => keep(saved.filter((_, j) => j !== i))}>✕</button>
          </div>)}
        </details>}
      </div>
      {written && <div className="panel flex flex-col gap-2 p-3">
        <div dir="auto" className="max-h-64 select-text overflow-auto whitespace-pre-wrap text-sm">{written}</div>
        <div className="flex justify-around font-semibold">
          <button onClick={() => navigator.clipboard.writeText(written).then(() => setReminder('Copy ho gaya'), () => setReminder('Copy nahi hua'))}>Copy</button>
          <button onClick={() => { keep([written, ...saved.filter((t) => t !== written)]); setReminder('Save ho gaya') }}>Save</button>
          <button onClick={() => void download()}>Download</button>
          <button onClick={() => setWritten('')}>Close</button>
        </div>
      </div>}
      {link && <a href={link} target="_blank" rel="noopener noreferrer" onClick={() => setLink('')} className="truncate rounded-lg bg-[#2de39a] p-3 text-center font-semibold text-black">Open {link}</a>}

      <section className="neon p-3">
        <div className="flex items-center justify-between">
          <button onClick={mic} className={`flex items-center gap-3 text-lg font-bold text-[#00e5ff] ${muted ? 'opacity-40' : ''}`}>{icon('M9 5a3 3 0 016 0v6a3 3 0 01-6 0zM5 11a7 7 0 0014 0M12 18v3M8 21h8', 'h-8 w-8')}AWAAZ</button>
          {live && <button onClick={toggle} className="text-sm font-semibold text-[#ff5c6c]">Stop</button>}
        </div>
        <canvas ref={canvas} width={320} height={120} onClick={mic} className="h-24 w-full" />
      </section>

      {settings && sheet('Setting', () => setSettings(false), <>
        <p className="text-xs text-[#7f93ad]">Keys aur PIN sirf is phone ke browser mein save hote hain.</p>
        {keys.map((k, i) => <input key={i} type="password" value={k} placeholder={`Gemini key ${i + 1}`} autoComplete="off" onChange={(e) => setKeys(keys.map((x, j) => (j === i ? e.target.value : x)))} className={field} />)}
        <input type="password" value={groq} placeholder="Groq key (yaaddasht)" autoComplete="off" onChange={(e) => setGroq(e.target.value)} className={field} />
        <input type="password" inputMode="numeric" value={pin} placeholder="Lock PIN (khali = lock band)" autoComplete="new-password" onChange={(e) => setPin(e.target.value.replace(/\D/g, ''))} className={field} />
        <button onClick={save} className={main}>Save</button>
        {isAndroid && <div className="panel flex flex-col gap-2 p-3 text-xs">
          <h3 className="text-sm font-semibold">Permissions &amp; Setup</h3>
          {([['Microphone', perm.mic, () => EraControl.requestBasic()], ['Notifications', perm.notifications, () => EraControl.requestBasic()], ['Floating bubble (overlay)', perm.overlay, () => EraControl.openOverlaySettings()]] as const).map(([n, ok, ask]) =>
            <button key={n} onClick={ask} className="panel flex justify-between p-2"><span>{n}</span><b style={{ color: ok ? '#2de39a' : '#f5c542' }}>{ok ? 'on' : 'ijazat dein'}</b></button>)}
          <p>Accessibility: <b style={{ color: access ? '#2de39a' : '#f5c542' }}>{access ? 'on' : 'off'}</b></p>
          <p className="text-[#7f93ad]">Back, Home, Recents aur Notifications ke liye. Downloaded apps mein "ERA Control" on karein.</p>
          <button onClick={() => EraControl.openAccessibilitySettings()} className={main}>Accessibility kholein</button>
          <p className="text-[#7f93ad]">Agar "Restricted setting" aaye: App settings kholein, ⋮ menu se "Allow restricted settings" dabayein.</p>
          <button onClick={() => EraControl.openAppSettings()} className="panel p-2">App settings</button>
        </div>}
      </>)}

      {modal === 'character' && sheet('Character', () => setModal(''), <>
        <input value={draft.name} maxLength={24} placeholder="Assistant name" onChange={(e) => setDraft({ ...draft, name: e.target.value })} className={field} />
        <input value={draft.user} maxLength={24} placeholder="Aap ka naam" onChange={(e) => setDraft({ ...draft, user: e.target.value })} className={field} />
        <div className="flex flex-wrap gap-1">
          {['Friendly & Helpful', 'Smart & Professional', 'Funny & Playful', 'Strict & Direct'].map((p) =>
            <button key={p} onClick={() => setDraft({ ...draft, style: p })} className={`rounded-full border border-[#00e5ff] px-3 py-1 text-xs ${draft.style === p ? 'bg-[#00e5ff] text-black' : ''}`}>{p}</button>)}
        </div>
        <textarea rows={4} value={draft.custom} placeholder="Kaise baat kare? Apne alfaaz mein likhein" onChange={(e) => setDraft({ ...draft, custom: e.target.value })} className={field} />
        <label className="text-xs">Avatar image<input type="file" accept="image/*" onChange={(e) => upload(e.target.files?.[0])} className={field} /></label>
        <button onClick={() => setDraft({ ...draft, avatar: '' })} className="panel p-2 text-sm">Default avatar</button>
        <button onClick={saveCharacter} className={main}>Save</button>
      </>)}

      {modal === 'memory' && sheet(`Yadasat (${memories.length})`, () => setModal(''), <>
        <input value={note} placeholder="Nayi baat likhein" onChange={(e) => setNote(e.target.value)} className={field} />
        <button onClick={() => { addMemory(note); setNote('') }} className={main}>Add</button>
        {memories.map((m, i) => <div key={m} className="panel flex justify-between gap-2 p-2 text-sm">{m}
          <button aria-label="Delete" onClick={() => { saveMemories(memories.filter((_, j) => j !== i)); setNow(new Date()) }} className="text-[#ff5c6c]">✕</button></div>)}
      </>)}
    </main>
  )
}
