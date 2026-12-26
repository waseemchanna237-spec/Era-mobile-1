import { Capacitor, registerPlugin } from '@capacitor/core'

export interface Result { ok: boolean; message: string }
export interface EraControlPlugin {
  status(): Promise<{ accessibility: boolean }>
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
