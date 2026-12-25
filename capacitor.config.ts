import type { CapacitorConfig } from '@capacitor/cli'

// Khali = app APK ke andar se chalegi.
// Live updates chahiye to likhein: 'https://era-mobile-1.vercel.app' (phir nayi APK banayein)
const VERCEL_URL = ''

const config: CapacitorConfig = {
  appId: 'com.era.assistant',
  appName: 'ERA',
  webDir: 'dist',
  ...(VERCEL_URL ? { server: { url: VERCEL_URL } } : {}),
}

export default config
