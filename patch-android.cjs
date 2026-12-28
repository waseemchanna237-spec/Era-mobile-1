// "npx cap sync" ke baad khud chalta hai: native files android folder mein rakhta hai
const fs = require('fs')
const path = require('path')
const at = (...p) => path.join(__dirname, ...p)
const main = at('android', 'app', 'src', 'main')
const manifest = path.join(main, 'AndroidManifest.xml')
if (!fs.existsSync(manifest)) process.exit(0)

const put = (file, ...dir) => {
  fs.mkdirSync(path.join(main, ...dir), { recursive: true })
  fs.copyFileSync(at(file), path.join(main, ...dir, file))
}
for (const f of ['MainActivity.java', 'EraControlPlugin.java', 'EraAccessibilityService.java', 'EraVoiceService.java', 'SmsReceiver.java', 'EraTts.java', 'EraApps.java', 'EraNotifyService.java']) put(f, 'java', 'com', 'era', 'assistant')
put('accessibility_service_config.xml', 'res', 'xml')

let xml = fs.readFileSync(manifest, 'utf8')
for (const p of ['SYSTEM_ALERT_WINDOW', 'FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_MICROPHONE', 'POST_NOTIFICATIONS', 'WAKE_LOCK', 'SEND_SMS', 'READ_CONTACTS', 'RECEIVE_SMS', 'READ_SMS', 'ACCESS_NETWORK_STATE']) {
  if (!xml.includes(`permission.${p}"`)) xml = xml.replace('</manifest>', `    <uses-permission android:name="android.permission.${p}" />\n</manifest>`)
}
if (!xml.includes('EraAccessibilityService')) {
  xml = xml.replace('</application>', `    <service
            android:name=".EraAccessibilityService"
            android:label="ERA Control"
            android:exported="false"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>
    </application>`)
  // installed apps ki list dekhne ke liye (QUERY_ALL_PACKAGES ki zaroorat nahi)
  xml = xml.replace('</manifest>', `    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
    </queries>
</manifest>`)
}
if (!xml.includes('EraVoiceService')) {
  xml = xml.replace('</application>', `    <service android:name=".EraVoiceService" android:exported="false" android:foregroundServiceType="microphone" />
    </application>`)
}
if (!xml.includes('SmsReceiver')) {
  xml = xml.replace('</application>', `    <receiver android:name=".SmsReceiver" android:exported="true" android:permission="android.permission.BROADCAST_SMS">
            <intent-filter><action android:name="android.provider.Telephony.SMS_RECEIVED" /></intent-filter>
        </receiver>
    </application>`)
  xml = xml.replace('</manifest>', `    <queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>\n</manifest>`)
}
if (!xml.includes('EraNotifyService')) {
  xml = xml.replace('</application>', `    <service android:name=".EraNotifyService" android:exported="true" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
            <intent-filter><action android:name="android.service.notification.NotificationListenerService" /></intent-filter>
        </service>
    </application>`)
}
if (!xml.includes('SET_ALARM')) xml = xml.replace('</manifest>', '    <uses-permission android:name="com.android.alarm.permission.SET_ALARM" />\n</manifest>')
fs.writeFileSync(manifest, xml)
if (!fs.readFileSync(manifest, 'utf8').includes('EraAccessibilityService')) throw new Error('ERA: manifest patch failed')
console.log('ERA native files added')
