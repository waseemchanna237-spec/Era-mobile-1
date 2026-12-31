import { useEffect, useState, type ReactNode } from 'react'
import { eraPic, eraVoices } from './meet'

// account sirf isi phone par: logout par data vault mein, login par wapas
const get = (k: string, d: any = null) => { try { return JSON.parse(localStorage.getItem(k)!) ?? d } catch { return d } }
const put = (k: string, v: unknown) => localStorage.setItem(k, JSON.stringify(v))
const dataKeys = () => Object.keys(localStorage).filter((k) => k.startsWith('era_') && k !== 'era_accounts' && k !== 'era_session')
const hash = async (s: string) => Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))).map((b) => b.toString(16).padStart(2, '0')).join('')

function logout() {
  if (!confirm('Logout karein? Yaadein is account mein mehfooz rahengi.')) return
  const data: Record<string, string> = {}
  dataKeys().forEach((k) => (data[k] = localStorage.getItem(k)!))
  const restore = () => Object.entries(data).forEach(([k, v]) => localStorage.setItem(k, v))
  dataKeys().forEach((k) => localStorage.removeItem(k))
  try { put('vault:' + get('era_session'), data) } catch { restore(); alert('Jagah kam hai, logout nahi hua'); return }
  localStorage.removeItem('era_session')
  location.reload()
}

const box = { position: 'fixed', inset: 0, zIndex: 9999, overflowY: 'auto', boxSizing: 'border-box', display: 'flex', flexDirection: 'column', gap: 12, justifyContent: 'safe center', padding: 24, background: '#04160c', color: '#fff' } as const
const field = { padding: 14, borderRadius: 10, border: '1px solid #22e06b66', background: '#0a2416', color: '#fff', fontSize: 16 } as const
const btn = { ...field, background: 'transparent', border: '2px solid #22e06b', boxShadow: '0 0 12px #22e06b, inset 0 0 8px #22e06b55' } as const
const pic = <img src={eraPic} style={{ width: 170, alignSelf: 'center', borderRadius: 20, boxShadow: '0 0 20px #22e06b' }} />

function Login({ done }: { done: () => void }) {
  const [mail, setMail] = useState('')
  const [pass, setPass] = useState('')
  const [err, setErr] = useState('')
  const [again, setAgain] = useState('')
  const [isNew, setNew] = useState(false)
  const go = async (create: boolean) => {
    const id = mail.trim().toLowerCase()
    if (!/^\S+@\S+\.\S+$/.test(id) || pass.length < 6) return setErr('Sahi email aur kam az kam 6 harf ka password likhein')
    if (create && pass !== again) return setErr('Dono password ek jaise nahi hain')
    const all = get('era_accounts', {})
    const h = await hash(id + ':' + pass)
    if (create && all[id]) return setErr('Yeh account pehle se hai, Login dabayein')
    if (!create && all[id] !== h) return setErr('Email ya password ghalat hai')
    if (create) put('era_accounts', { ...all, [id]: h })
    const saved = get('vault:' + id)
    if (saved) {
      Object.entries(saved as Record<string, string>).forEach(([k, v]) => localStorage.setItem(k, v))
      localStorage.removeItem('vault:' + id)
    }
    put('era_session', id)
    done()
  }
  return (
    <div style={box}>
      {pic}
      <h2>{isNew ? 'Naya account' : 'ERA login'}</h2>
      <input style={field} type="email" placeholder="Gmail ID" value={mail} onChange={(e) => setMail(e.target.value)} />
      <input style={field} type="password" placeholder={isNew ? 'ERA ke liye naya password' : 'ERA password'} value={pass} onChange={(e) => setPass(e.target.value)} />
      {isNew && <input style={field} type="password" placeholder="Password dobara likhein" value={again} onChange={(e) => setAgain(e.target.value)} />}
      <small>Gmail ka asli password na daalein.</small>
      {err && <small style={{ color: '#ff8a95' }}>{err}</small>}
      <button style={btn} onClick={() => go(isNew)}>{isNew ? 'Account banayein' : 'Login'}</button>
      <button style={btn} onClick={() => { setNew(!isNew); setErr('') }}>{isNew ? 'Pehle se account hai? Login' : 'Naya account banayein'}</button>
    </div>
  )
}

function Meeting({ done }: { done: () => void }) {
  const old = get('era_character', {})
  const [step, setStep] = useState(0)
  const [me, setMe] = useState<string>(old.user || '')
  const [era, setEra] = useState<string>(old.name || '')
  const [type, setType] = useState('')
  const [photo, setPhoto] = useState('')
  const next = () => setStep(step + 1)
  useEffect(() => {
    const a = new Audio(eraVoices[step])
    a.play().catch(() => {})
    return () => a.pause()
  }, [step])
  const pick = (file?: File) => {
    if (!file) return
    const img = new Image()
    img.onload = () => {
      const c = document.createElement('canvas')
      c.width = c.height = 200
      const s = Math.min(img.width, img.height)
      c.getContext('2d')!.drawImage(img, (img.width - s) / 2, (img.height - s) / 2, s, s, 0, 0, 200, 200)
      setPhoto(c.toDataURL('image/jpeg', 0.8))
    }
    img.src = URL.createObjectURL(file)
  }
  const finish = () => {
    put('era_character', { ...old, user: me, name: era || old.name || 'ERA', style: type || old.style || 'Friendly & Helpful' })
    const today = new Date().toLocaleDateString('en-CA')
    put('era_memories', [...get('era_memories', get('era_facts', [])), `${today}: pehli mulaqat hui, yeh ERA ka birthday hai. User ka naam ${me}.`])
    if (photo) put('era_photo', photo)
    put('era_meet', today)
    done()
  }
  return (
    <div style={box}>
      {pic}
      {step === 0 && <>
        <h2>Assalam o alaikum! Yeh hamari pehli mulaqat hai. Aap ka naam kya hai?</h2>
        <input style={field} value={me} onChange={(e) => setMe(e.target.value)} />
        <button style={btn} disabled={!me.trim()} onClick={next}>Aagey</button>
      </>}
      {step === 1 && <>
        <h2>Aap mujhe kis naam se bulana chahenge?</h2>
        <input style={field} placeholder="Jaise Tamanna" value={era} onChange={(e) => setEra(e.target.value)} />
        <button style={btn} onClick={next}>Aagey</button>
      </>}
      {step === 2 && <>
        <h2>Aap ko kaisa dost chahiye?</h2>
        {['Hansmukh', 'Sanjeeda', 'Madadgar', 'Ustaad'].map((t) => <button key={t} style={btn} onClick={() => { setType(t); next() }}>{t}</button>)}
      </>}
      {step === 3 && <>
        <h2>Chahein to apni ek tasveer dein.</h2>
        {photo && <img src={photo} style={{ width: 120, borderRadius: '50%', alignSelf: 'center' }} />}
        <input type="file" accept="image/*" onChange={(e) => pick(e.target.files?.[0])} />
        <button style={btn} onClick={next}>{photo ? 'Aagey' : 'Abhi nahi'}</button>
      </>}
      {step === 4 && <>
        <h2>Shukriya {me}! Ab bas aap ki awaaz sunne ka intezar hai…</h2>
        <button style={btn} onClick={finish}>ERA Active karein</button>
        <small>Mic band ho to andar likh kar baat kar sakte hain.</small>
      </>}
    </div>
  )
}

export default function Account({ children }: { children: ReactNode }) {
  const [, setN] = useState(0)
  const refresh = () => setN((n) => n + 1)
  if (!get('era_session')) return <Login done={refresh} />
  const met: string | null = get('era_meet')
  if (!met) return <Meeting done={refresh} />
  const today = new Date().toLocaleDateString('en-CA')
  const birthday = today.slice(5) === met.slice(5) && today > met
  const photo = get('era_photo')
  return (
    <>
      {children}
      <div style={{ position: 'fixed', top: 'env(safe-area-inset-top, 0px)', left: '50%', transform: 'translateX(-50%)', display: 'flex', gap: 8, alignItems: 'center', zIndex: 50 }}>
        {photo && <img src={photo} style={{ width: 32, height: 32, borderRadius: '50%' }} />}
        {birthday && <span>🎂 Aaj ERA ka birthday hai!</span>}
        <button onClick={logout} style={{ fontSize: 11 }}>Logout</button>
      </div>
    </>
  )
}
