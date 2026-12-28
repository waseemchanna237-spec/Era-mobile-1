import { useEffect, useRef, useState } from 'react'
import { Era, loadKeys, loadCharacter, loadMemories, saveMemories, addMemory, type Status } from './era'
import avatar from './era-face.jpg'
import hero from './era-hero2.jpg'
import { EraControl, isAndroid } from './control'
import { Capacitor } from '@capacitor/core'

const DOCK = [['TradingView', 'https://www.tradingview.com/chart/'], ['YouTube', 'https://youtube.com'], ['Google', 'https://google.com'], ['WhatsApp', 'https://web.whatsapp.com']]

type Msg = { id: number; me?: boolean; text?: string; img?: string; name?: string }
const THEMES: Record<string, [string, number]> = { blue: ['#19b8ff', 0], green: ['#2de39a', -60], red: ['#ff3b5c', 145], purple: ['#b05cff', 65] }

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
  const [chat, setChat] = useState<Msg[]>(() => [{ id: Date.now(), text: 'Aap wapas aa gaye, mujhe bohot khushi hui. Batayein, main kya karun? ♡' }])
  const [pop, setPop] = useState<'' | 'theme' | 'plus'>('')
  const [theme, setTheme] = useState(() => localStorage.getItem('era_theme') || 'blue')
  const add = (m: Omit<Msg, 'id'>) => setChat((c) => [...c.slice(-30), { id: Date.now() + Math.random(), ...m }])
  const fileRef = useRef<{ id: number; data: string; mimeType: string }>()
  const actRef = useRef<(a: string) => Promise<string>>(async () => 'nothing written yet')
  const box = useRef<HTMLDivElement>(null)
  const onBubble = useRef<(a: string) => void>(() => {})
  const canvas = useRef<HTMLCanvasElement>(null)
  const term = useRef<HTMLDivElement>(null)
  const log = (m: string) => setLogs((l) => [...l.slice(-60), m])
  const [era] = useState(() => new Era({ status: setStatus, log, slot: (i, n) => setSlot([i, n]), latency: setMs, link: setLink, alert: setReminder, write: (t: string) => add({ text: t }), act: (a: string) => actRef.current(a) }))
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
    const g = canvas.current?.getContext('2d')
    if (!g) return // PIN screen par canvas nahi hota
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
      g.fillStyle = g.shadowColor = THEMES[theme][0]; g.shadowBlur = 8
      for (let i = 0; i < 23; i++) {
        const d = Math.abs(i - 11)
        const base = (1 - d / 13) * (i % 2 ? 55 : 90)
        const h = an ? 6 + (data[d * 2] / 255) * 108 : base
        g.beginPath(); g.roundRect(i * 13.6 + 7, 60 - h / 2, 7, h, 4); g.fill()
      }
    }
    id = requestAnimationFrame(draw)
    return () => cancelAnimationFrame(id)
  }, [era, status, theme, locked])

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
  const download = async (text: string) => {
    if (isAndroid) return (await EraControl.saveText({ text })).message
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob([text], { type: 'text/plain' })); a.download = 'era.txt'; a.click()
    return 'Download ho gaya'
  }
  const copy = (text: string) => isAndroid ? EraControl.copyText({ text }).then((r) => r.message, () => 'Copy nahi hua') : navigator.clipboard.writeText(text).then(() => 'Copy ho gaya', () => 'Copy nahi hua, button dabayein')
  actRef.current = async (action) => {
    const last = [...chat].reverse().find((m) => !m.me && m.text)?.text
    if (!last) return 'nothing written yet'
    const r = await (action === 'copy' ? copy(last) : download(last))
    setReminder(r); return r
  }
  const reply = async (q: string) => {
    setWriting(true)
    try { add({ text: await era.chat(q, fileRef.current) }) } catch (err) { setReminder(err instanceof Error ? err.message : 'Error') }
    setWriting(false)
  }
  const send = () => {
    const q = topic.trim()
    if (/^(era )?(ruko|stop|band karo)$/i.test(q)) { era.halted = true; setTopic(''); return }
    if (!q || writing) return
    setTopic(''); add({ me: true, text: q }); void reply(q)
  }
  const attach = async (file?: File) => {
    if (!file) return
    if (file.size > 10e6) return setReminder('File 10 MB se chhoti honi chahiye')
    try {
      let url: string
      if (file.type.startsWith('image/')) {
        const img = await createImageBitmap(file)
        const k = Math.min(1, 1024 / Math.max(img.width, img.height))
        const c = document.createElement('canvas')
        c.width = img.width * k; c.height = img.height * k
        c.getContext('2d')!.drawImage(img, 0, 0, c.width, c.height)
        url = c.toDataURL('image/jpeg', 0.8)
      } else {
        url = await new Promise<string>((ok, no) => { const r = new FileReader(); r.onload = () => ok(String(r.result)); r.onerror = no; r.readAsDataURL(file) })
      }
      const pdf = !url.startsWith('data:image')
      const id = Date.now()
      fileRef.current = { id, data: url.split(',')[1], mimeType: pdf ? 'application/pdf' : 'image/jpeg' }
      setChat((c) => [...c, { id, me: true, ...(pdf ? { name: file.name } : { img: url }) }])
      if (pdf) await reply('Is file ko samjho aur mukhtasar batao, Roman Urdu mein.')
      else if (live) await era.showPicture(fileRef.current.data)
      else await reply('Is picture ko us ke topic ke mutabiq dekho aur batao.')
    } catch (err) { setReminder(err instanceof Error ? err.message : 'File nahi bheji ja saki') }
  }
  const remove = (id: number) => {
    if (fileRef.current?.id === id) fileRef.current = undefined
    setChat((c) => c.filter((m) => m.id !== id))
  }
  useEffect(() => {
    document.documentElement.style.setProperty('--c', THEMES[theme][0])
    try { localStorage.setItem('era_theme', theme) } catch { /* sirf yaad nahi rahega */ }
  }, [theme])
  useEffect(() => { box.current?.scrollTo(0, box.current.scrollHeight) }, [chat, writing])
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
  const main = 'rounded bg-[var(--c)] p-2 font-semibold text-black'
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
      <h1 className="text-2xl text-[var(--c)]">{ch.name} ❤️</h1>
      <input type="password" inputMode="numeric" placeholder="PIN" value={entry} onChange={(e) => { setEntry(e.target.value); if (e.target.value === pin) setLocked(false) }} className={field} />
    </main>
  )

  const icon = (d: string, cls = 'h-5 w-5') => <svg viewBox="0 0 24 24" className={`${cls} shrink-0 text-[var(--c)]`} fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><path d={d} /></svg>
  const GEAR = 'M12 8a4 4 0 100 8 4 4 0 000-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2'
  const CAL = 'M4 6h16v15H4zM4 11h16M8 3v5M16 3v5'
  const buttons = [
    ['Setting', 'M12 4a4 4 0 100 8 4 4 0 000-8zM4 21c0-8 16-8 16 0z', () => setSettings(true)],
    ['Character', 'M12 5C9 2 5 4 6 8c-4 1-3 7 0 8 0 4 4 5 6 3 2 2 6 1 6-3 3-1 4-7 0-8 1-4-3-6-6-3zM12 5v14', () => { setDraft(ch); setModal('character') }],
    ['Yadasat', 'M4 6c0-4 16-4 16 0s-16 4-16 0v12c0 4 16 4 16 0V6M4 12c0 4 16 4 16 0', () => setModal('memory')],
  ] as const

  const svg = (d: string) => <svg viewBox="0 0 24 24" className="h-6 w-6 text-[var(--c)]" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={d} /></svg>
  const hue = { filter: `hue-rotate(${THEMES[theme][1]}deg)` }
  const fade = 'radial-gradient(closest-side, #000 72%, transparent)'
  const side = [
    ['📖 Yaaddasat', () => setModal('memory')],
    ['🌐 Browser', () => setMenu(!menu)],
    ['⚙️ Settings', () => setSettings(true)],
    ['👤 Character', () => { setDraft(ch); setModal('character') }],
  ] as const
  return (
    <main className="mx-auto flex h-dvh max-w-md flex-col gap-2 p-2" style={Capacitor.isNativePlatform() ? { paddingTop: 'max(env(safe-area-inset-top), 2.25rem)', paddingBottom: 'max(env(safe-area-inset-bottom), 3.25rem)' } : undefined}>
      <style>{`@keyframes sway{from{transform:rotate(-1.3deg)}to{transform:rotate(1.8deg) translateX(2px)}}@keyframes sway2{from{transform:rotate(1.5deg)}to{transform:rotate(-1.6deg) translateX(-2px)}}@media(prefers-reduced-motion:reduce){.hair{animation:none!important}}`}</style>
      <header className="flex items-center justify-between">
        <b className="text-3xl tracking-[.3em] text-[var(--c)] [text-shadow:0_0_12px_var(--c)]">{ch.name} <span className="text-[#e06bff]">♥</span></b>
        <div className="flex items-center gap-2 text-sm">
          <div className="relative">
            <button aria-label="Color badlein" onClick={() => setPop(pop === 'theme' ? '' : 'theme')} className="neon !rounded-full px-2 py-1">🎨</button>
            {pop === 'theme' && <div className="neon absolute right-0 top-full z-20 mt-1 flex flex-col gap-2 !bg-[#061024] p-3">
              {Object.entries(THEMES).map(([k, [c]]) => <button key={k} onClick={() => { setTheme(k); setPop('') }} className="flex items-center gap-2 capitalize">
                <i className="h-5 w-5 rounded-full" style={{ background: c }} />{k}{k === theme ? ' ✓' : ''}</button>)}
            </div>}
          </div>
          <span className="neon !rounded-full px-3 py-1"><span style={{ color: live ? '#2de39a' : '#7f93ad' }}>●</span> {live ? 'Online' : 'Offline'}</span>
        </div>
      </header>
      <div className="relative -mx-2 shrink-0 aspect-[941/702]" style={hue}>
        <img src={ch.avatar || hero} alt={ch.name} className="absolute inset-0 h-full w-full object-cover" />
        {!ch.avatar && ([['54%', 'sway', '3.2s'], ['85%', 'sway2', '2.7s']] as const).map(([x, name, time]) => {
          const mask = `radial-gradient(ellipse 14% 34% at ${x} 50%, #000 50%, transparent)`
          return <img key={x} src={hero} alt="" className="hair absolute inset-0 h-full w-full object-cover" style={{ animation: `${name} ${time} ease-in-out infinite alternate`, transformOrigin: '70% 15%', maskImage: mask, WebkitMaskImage: mask }} />
        })}
        {side.map(([n, f], i) => <button key={n} aria-label={n} onClick={f} className={`absolute left-[2%] h-[13.8%] w-[28%] rounded-xl ${ch.avatar ? 'neon text-sm' : ''}`} style={{ top: `${14.4 + i * 16.8}%` }}>{ch.avatar ? n : ''}</button>)}
      </div>
      {menu && <div className="neon flex flex-col gap-1 p-2">
        <nav className="grid grid-cols-4 gap-1">{DOCK.map(([n, u]) => <a key={n} href={u} target="_blank" rel="noopener noreferrer" className="neon py-2 text-center text-[10px]">{n}</a>)}</nav>
        <div className="h-16 overflow-y-auto font-mono text-[10px]">{logs.map((l, i) => <div key={i}>{l}</div>)}</div>
      </div>}
      {reminder && <button onClick={() => setReminder('')} className="rounded-lg bg-[#f5c542] p-2 text-sm font-semibold text-black">{reminder}</button>}
      {link && <a href={link} target="_blank" rel="noopener noreferrer" onClick={() => setLink('')} className="truncate rounded-lg bg-[#2de39a] p-2 text-center text-sm text-black">Open {link}</a>}
      <section className="neon shrink-0 px-2 py-1">
        <div className="flex items-center gap-2">
          <button aria-label="Awaaz" onClick={mic} className={`neon !rounded-full p-2 text-xl ${muted ? 'opacity-40' : ''}`}>{svg('M9 5a3 3 0 016 0v6a3 3 0 01-6 0zM5 11a7 7 0 0014 0M12 18v3')}</button>
          <canvas ref={canvas} width={320} height={120} onClick={mic} className="h-9 min-w-0 flex-1" />
          {live && <button onClick={toggle} className="text-sm font-semibold text-[#ff5c6c]">⏹ Stop</button>}
        </div>
        <div className="text-center text-xs text-[var(--c)]">{!live ? 'Mic dabayein' : muted ? 'Mic band hai' : status === 'SPEAKING' ? 'Bol rahi hoon...' : 'Sun rahi hoon... ♡'}</div>
      </section>
      <section className="neon flex min-h-0 flex-1 flex-col gap-2 p-2">
        <div className="flex justify-between font-semibold"><span>💬 {ch.name}</span><button aria-label="Chat saaf karein" onClick={() => { setChat([]); fileRef.current = undefined }}>🗑️</button></div>
        <div ref={box} className="flex min-h-0 flex-1 flex-col gap-2 overflow-y-auto">
          {chat.map((m) => <div key={m.id} className={`panel max-w-[88%] shrink-0 p-2 text-sm ${m.me ? 'self-end' : 'self-start'}`}>
            <div className="flex justify-between gap-4 text-xs"><b className="text-[var(--c)]">{m.me ? ch.user || 'Aap' : <>{ch.name} <span className="text-[#e06bff]">♥</span></>}</b>
              <span className="opacity-60">{new Date(m.id).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' })}</span></div>
            {m.img && <img src={m.img} alt="Bheji hui picture" className="max-h-40 rounded" />}
            {m.name && <div>📄 {m.name}</div>}
            {m.text && <div dir="auto" className="select-text whitespace-pre-wrap">{m.text}</div>}
            <div className="mt-1 flex justify-end gap-3 text-xs text-[var(--c)]">
              {!m.me && m.text && <>
                <button onClick={() => void copy(m.text!).then(setReminder)}>Copy</button>
                <button onClick={() => void download(m.text!).then(setReminder)}>Download</button>
                <a href={`https://wa.me/?text=${encodeURIComponent(m.text)}`} target="_blank" rel="noopener noreferrer">WhatsApp</a>
                <button onClick={() => { keep([m.text!, ...saved.filter((t) => t !== m.text)]); setReminder('Save ho gaya') }}>Save</button>
              </>}
              <button aria-label="Delete" onClick={() => remove(m.id)}>🗑️</button>
            </div>
          </div>)}
          {writing && <div className="text-xs">Likh rahi hoon...</div>}
        </div>
        <div className="flex items-center gap-2">
          <div className="relative">
            <button aria-label="Picture ya file" onClick={() => setPop(pop === 'plus' ? '' : 'plus')} className="neon !rounded-full px-3 py-1 text-xl">＋</button>
            {pop === 'plus' && <div className="neon absolute bottom-full left-0 z-20 mb-2 flex w-32 flex-col gap-3 !bg-[#061024] p-3">
              {([['📷 Photos', 'image/*'], ['📄 Files', 'application/pdf']] as const).map(([n, type]) => <label key={n}>{n}
                <input type="file" accept={type} className="hidden" onChange={(e) => { setPop(''); void attach(e.target.files?.[0]); e.target.value = '' }} /></label>)}
            </div>}
          </div>
          <input value={topic} onChange={(e) => setTopic(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && send()} placeholder="Type a message..." className="panel min-w-0 flex-1 px-3 py-2 text-sm" />
          <button aria-label="Bhejein" onClick={send} className="neon !rounded-full px-3 py-2">{svg('M3 11l18-8-8 18-2-8z')}</button>
        </div>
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
          <button onClick={() => EraControl.appPermissions()} className={main}>App permissions (kis app ko control karun)</button>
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
            <button key={p} onClick={() => setDraft({ ...draft, style: p })} className={`rounded-full border border-[var(--c)] px-3 py-1 text-xs ${draft.style === p ? 'bg-[var(--c)] text-black' : ''}`}>{p}</button>)}
        </div>
        <textarea rows={4} value={draft.custom} placeholder="Kaise baat kare? Apne alfaaz mein likhein" onChange={(e) => setDraft({ ...draft, custom: e.target.value })} className={field} />
        <label className="text-xs">Avatar image<input type="file" accept="image/*" onChange={(e) => upload(e.target.files?.[0])} className={field} /></label>
        <button onClick={() => setDraft({ ...draft, avatar: '' })} className="panel p-2 text-sm">Default avatar</button>
        <button onClick={saveCharacter} className={main}>Save</button>
      </>)}

      {modal === 'memory' && sheet(`Yadasat (${memories.length})`, () => setModal(''), <>
        {saved.map((t, i) => <div key={t} className="panel flex justify-between gap-2 p-2 text-sm"><button className="truncate" onClick={() => { add({ text: t }); setModal('') }}>📝 {t.slice(0, 40)}</button><button aria-label="Delete" onClick={() => keep(saved.filter((_, j) => j !== i))}>✕</button></div>)}
        <input value={note} placeholder="Nayi baat likhein" onChange={(e) => setNote(e.target.value)} className={field} />
        <button onClick={() => { addMemory(note); setNote('') }} className={main}>Add</button>
        {memories.map((m, i) => <div key={m} className="panel flex justify-between gap-2 p-2 text-sm">{m}
          <button aria-label="Delete" onClick={() => { saveMemories(memories.filter((_, j) => j !== i)); setNow(new Date()) }} className="text-[#ff5c6c]">✕</button></div>)}
      </>)}
    </main>
  )
}
