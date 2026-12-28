import { Capacitor, registerPlugin } from '@capacitor/core'

export interface Result { ok: boolean; message: string }
export interface EraControlPlugin {
  appPermissions(): Promise<void>
  screenAction(o: { label: string; text: string; confirmed: string }): Promise<{ ok: boolean; message: string }>
  reminder(o: { text: string; seconds: number }): Promise<{ ok: boolean; message: string }>
  status(): Promise<{ accessibility: boolean; overlay: boolean; mic: boolean; notifications: boolean }>
  requestBasic(): Promise<void>
  openOverlaySettings(): Promise<void>
  bubble(o: { on: boolean; muted?: boolean; image?: string }): Promise<void>
  addListener(event: 'bubble', cb: (e: { action: 'tap' | 'stop' }) => void): Promise<{ remove(): void }>
  addListener(event: 'sms', cb: (s: { sender: string; body: string }) => void): Promise<{ remove(): void }>
  readSms(o: { name: string }): Promise<Result>
  readWhatsApp(o: { name: string; app: string }): Promise<Result>
  saveText(o: { text: string }): Promise<Result>
  sendHere(o: { message: string }): Promise<Result>
  showDashboard(): Promise<Result>
  copyText(o: { text: string }): Promise<Result>
  readScreen(o: { scroll: string }): Promise<Result>
  askAI(o: { app: string; message: string }): Promise<Result>
  readStatus(o: { mine: boolean; app: string }): Promise<Result>
  whatsappSearch(o: { heard: string; name: string; message: string; app: string; pick: number }): Promise<Result>
  findContact(o: { name: string }): Promise<Result>
  openAccessibilitySettings(): Promise<void>
  openAppSettings(): Promise<void>
  openApp(o: { name: string }): Promise<Result>
  navigate(o: { action: string }): Promise<Result>
  sendSms(o: { to: string; message: string }): Promise<Result>
  whatsapp(o: { to: string; message: string; app: string }): Promise<Result>
  mobileData(o: { state: string }): Promise<Result>
  volume(o: { stream: string; action: string }): Promise<Result>
}
export const isAndroid = Capacitor.getPlatform() === 'android'
export const EraControl = registerPlugin<EraControlPlugin>('EraControl')
