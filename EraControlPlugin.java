package com.era.assistant;

import android.Manifest;
import android.app.AlertDialog;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;
import com.getcapacitor.PermissionState;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "EraControl", permissions = {
    @Permission(alias = "mic", strings = { Manifest.permission.RECORD_AUDIO }),
    @Permission(alias = "notify", strings = { "android.permission.POST_NOTIFICATIONS" }),
    @Permission(alias = "incoming", strings = { Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS }),
    @Permission(alias = "sms", strings = { Manifest.permission.SEND_SMS }),
    @Permission(alias = "contacts", strings = { Manifest.permission.READ_CONTACTS })
})
public class EraControlPlugin extends Plugin {

    private void done(PluginCall call, boolean ok, String message) {
        if (!ok && EraAccessibilityService.instance == null
                && (message.contains("ERA Control") || message.contains("Accessibility"))) {
            try {
                getContext().startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
            message = "Meri service ruk gayi hai. Settings khol di hain: ERA Control ko off karke dobara on karein. Tell the user exactly this.";
        }
        JSObject r = new JSObject();
        r.put("ok", ok);
        r.put("message", message);
        call.resolve(r);
    }

    @PluginMethod
    public void screenAction(PluginCall call) {
        EraAccessibilityService s = EraAccessibilityService.instance;
        if (s == null) { done(call, false, "Ask the user to turn on ERA Control"); return; }
        String label = call.getString("label", "").trim();
        String text = call.getString("text", "");
        boolean risky = label.toLowerCase().matches("(?s).*(block|delete|remove|report|post|upload|publish|save|log ?out|clear|yes).*");
        if (text.isEmpty() && risky && !"yes".equals(call.getString("confirmed"))) {
            done(call, false, "NOT tapped. Ask the user to confirm, then call again with confirmed = yes.");
            return;
        }
        boolean ok = !text.isEmpty() ? s.typeAny(text) : !label.isEmpty() && s.tapAny(label);
        done(call, ok, ok ? "done. Read the screen to check the result." : "Not found, or this app is not allowed in App permissions.");
    }

    @PluginMethod
    public void reminder(PluginCall call) {
        try {
            getActivity().startActivity(new android.content.Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, call.getInt("seconds", 60))
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, call.getString("text", "ERA"))
                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true));
            done(call, true, "phone timer set");
        } catch (Exception e) { done(call, false, "could not set the phone timer"); }
    }

    @PluginMethod
    public void appPermissions(PluginCall call) {
        getActivity().runOnUiThread(() -> EraApps.show(getActivity()));
        call.resolve();
    }

    @PluginMethod
    public void status(PluginCall call) {
        JSObject r = new JSObject();
        r.put("accessibility", EraAccessibilityService.instance != null);
        r.put("overlay", Settings.canDrawOverlays(getContext()));
        r.put("mic", getPermissionState("mic") == PermissionState.GRANTED);
        r.put("notifications", androidx.core.app.NotificationManagerCompat.from(getContext()).areNotificationsEnabled());
        call.resolve(r);
    }

    @PluginMethod
    public void openAccessibilitySettings(PluginCall call) {
        Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }

    @PluginMethod
    public void openAppSettings(PluginCall call) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getContext().getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }

    private static EraControlPlugin self;

    static void smsIn(JSObject sms) {
        if (self != null) self.notifyListeners("sms", sms, true);
    }

    @Override
    public void load() {
        self = this;
        EraVoiceService.listener = action -> notifyListeners("bubble", new JSObject().put("action", action));
    }

    @Override
    protected void handleOnDestroy() {
        getContext().stopService(new Intent(getContext(), EraVoiceService.class));
    }

    @PluginMethod
    public void requestBasic(PluginCall call) {
        String[] aliases = Build.VERSION.SDK_INT >= 33 ? new String[] { "mic", "notify", "incoming" } : new String[] { "mic", "incoming" };
        requestPermissionForAliases(aliases, call, "basicResult");
    }

    @PermissionCallback
    private void basicResult(PluginCall call) {
        call.resolve();
    }

    @PluginMethod
    public void openOverlaySettings(PluginCall call) {
        getContext().startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getContext().getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        call.resolve();
    }

    @PluginMethod
    public void bubble(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!call.getBoolean("on", false)) {
                getContext().stopService(new Intent(getContext(), EraVoiceService.class));
                call.resolve();
                return;
            }
            EraVoiceService.muted = call.getBoolean("muted", false);
            String image = call.getString("image", "");
            if (!image.isEmpty()) {
                byte[] bytes = android.util.Base64.decode(image.substring(image.indexOf(',') + 1), android.util.Base64.DEFAULT);
                EraVoiceService.picture = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            }
            try {
                if (EraVoiceService.instance != null) EraVoiceService.instance.draw();
                else {
                    if (Build.VERSION.SDK_INT >= 26) getBridge().getWebView()
                            .setRendererPriorityPolicy(android.webkit.WebView.RENDERER_PRIORITY_IMPORTANT, false);
                    androidx.core.content.ContextCompat.startForegroundService(getContext(),
                            new Intent(getContext(), EraVoiceService.class));
                }
                call.resolve();
            } catch (Exception e) {
                call.reject(String.valueOf(e.getMessage()));
            }
        });
    }

    // Background se dialog dikhane ke liye ERA ko saamne lata hai
    private void front() {
        if (!Settings.canDrawOverlays(getContext())) return;
        getContext().startActivity(getContext().getPackageManager()
                .getLaunchIntentForPackage(getContext().getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    private static String clean(String s) {
        return s.toLowerCase().replaceAll("[^\\p{L}\\p{N}]", "");
    }

    @PluginMethod
    public void openApp(PluginCall call) {
        String wanted = clean(call.getString("name", ""));
        if (wanted.isEmpty()) {
            done(call, false, "app name missing");
            return;
        }
        PackageManager pm = getContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);

        String pkg = null;
        String label = null;
        int best = 0;
        for (ResolveInfo info : pm.queryIntentActivities(main, 0)) {
            String name = info.loadLabel(pm).toString();
            String c = clean(name);
            if (c.isEmpty()) continue;
            int score = c.equals(wanted) ? 3 : c.startsWith(wanted) ? 2 : c.contains(wanted) ? 1 : 0;
            if (score > best) {
                best = score;
                pkg = info.activityInfo.packageName;
                label = name;
            }
        }
        if (wanted.contains("business") && (wanted.contains("whatsapp") || wanted.startsWith("wa"))) {
            pkg = "com.whatsapp.w4b";
            label = "WhatsApp Business";
        }
        Intent launch = pkg == null ? null : pm.getLaunchIntentForPackage(pkg);
        if (launch == null) {
            done(call, false, "app not installed or not found");
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(launch);
        done(call, true, "opened " + label);
    }

    @PluginMethod
    public void navigate(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        if (service == null) {
            done(call, false, "Accessibility permission is off. Ask the user to enable it in Setting.");
            return;
        }
        boolean ok = service.run(call.getString("action", ""));
        done(call, ok, ok ? "done" : "action failed");
    }

    @PluginMethod
    public void volume(PluginCall call) {
        AudioManager audio = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        int stream = "ring".equals(call.getString("stream")) ? AudioManager.STREAM_RING : AudioManager.STREAM_MUSIC;
        String action = call.getString("action", "");
        int direction;
        switch (action) {
            case "up": direction = AudioManager.ADJUST_RAISE; break;
            case "down": direction = AudioManager.ADJUST_LOWER; break;
            case "mute": direction = AudioManager.ADJUST_MUTE; break;
            case "unmute": direction = AudioManager.ADJUST_UNMUTE; break;
            default: done(call, false, "unknown action"); return;
        }
        try {
            audio.adjustStreamVolume(stream, direction, AudioManager.FLAG_SHOW_UI);
            done(call, true, "volume " + audio.getStreamVolume(stream) + " of " + audio.getStreamMaxVolume(stream));
        } catch (SecurityException e) {
            done(call, false, "Android blocked this change (Do Not Disturb)");
        }
    }

    @PluginMethod
    public void sendSms(PluginCall call) { start(call); }

    @PluginMethod
    public void whatsapp(PluginCall call) { start(call); }

    @PluginMethod
    public void readWhatsApp(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        if (service == null) { done(call, false, "Ask the user to turn on ERA Control in Accessibility settings"); return; }
        String pkg = "business".equals(call.getString("app")) ? "com.whatsapp.w4b" : "com.whatsapp";
        String name = call.getString("name", "").trim();
        android.content.Intent i = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { done(call, false, "that WhatsApp is not installed"); return; }
        String number = "";
        if (!name.isEmpty() && !isName(name)) number = name;
        else if (!name.isEmpty() && getPermissionState("contacts") == PermissionState.GRANTED) {
            java.util.List<String[]> found = search(name, new boolean[1]);
            if (found.size() > 1) { done(call, false, choices(found) + "Then call readWhatsApp again with the chosen NUMBER as name."); return; }
            if (found.size() == 1) number = found.get(0)[1];
        }
        boolean direct = !number.isEmpty();
        if (direct) i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + international(number))).setPackage(pkg);
        // chat list se shuru
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
        getContext().startActivity(i);
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable read = () -> {
            String text = service.screenText(pkg);
            done(call, text != null, text != null ? text : "WhatsApp did not come on screen. Phone must be unlocked.");
        };
        h.postDelayed(() -> {
            if (name.isEmpty() || direct) read.run();
            else openByName(call, service, pkg, name, h, read, 0);
        }, 3000);
    }

    private void openByName(PluginCall call, EraAccessibilityService service, String pkg, String name,
            android.os.Handler h, Runnable read, int tries) {
        boolean onScreen = service.screenText(pkg) != null;
        if (onScreen && service.openChat(name)) h.postDelayed(read, 2000);
        else if (onScreen && tries < 6 && service.scrollDown())
            h.postDelayed(() -> openByName(call, service, pkg, name, h, read, tries + 1), 1000);
        else done(call, false, "chat not found in the list: " + name);
    }

    // likha hua text Downloads folder mein
    @PluginMethod
    public void saveText(PluginCall call) {
        String text = call.getString("text", "");
        if (Build.VERSION.SDK_INT < 29) {
            Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
            getActivity().startActivity(Intent.createChooser(share, "Save / Share"));
            done(call, true, "Kahan save karna hai, chunein");
            return;
        }
        android.content.ContentValues values = new android.content.ContentValues();
        String name = "ERA-" + System.currentTimeMillis() + ".txt";
        values.put("_display_name", name);
        values.put("mime_type", "text/plain");
        try {
            Uri uri = getContext().getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            try (java.io.OutputStream out = getContext().getContentResolver().openOutputStream(uri)) {
                out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            done(call, true, "Downloads mein save: " + name);
        } catch (Exception e) {
            done(call, false, "Save nahi hua: " + e.getMessage());
        }
    }

    // khuli chat mein hi bhejo, ERA ko aage mat lao
    @PluginMethod
    public void sendHere(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        String text = call.getString("message", "");
        String chat = service == null ? null : service.openChatName();
        String pkg = chat == null || text.isEmpty() ? null : service.typeHere(text);
        if (pkg == null) {
            done(call, false, "NOT sent: no WhatsApp chat is open. Ask the user whom to send to.");
            return;
        }
        pressSend(call, chat, pkg, 4);
    }

    @PluginMethod
    public void whatsappSearch(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        String said = call.getString("name", "").trim();
        String known = remembered(said);
        String name = known != null ? known : said;
        if (known == null && !said.isEmpty() && getPermissionState("contacts") == PermissionState.GRANTED) {
            String close = closeNames(said);
            if (!close.isEmpty()) {
                asked = said;
                done(call, false, "NOT sent or opened. No exact contact. Similar: " + close
                        + ". Ask the user which one, then call again with that exact name and heard = \"" + said + "\".");
                return;
            }
        }
        String pkg = "business".equals(call.getString("app")) ? "com.whatsapp.w4b" : "com.whatsapp";
        Intent i = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (service == null || i == null || name.isEmpty()) {
            done(call, false, service == null ? "Ask the user to turn on ERA Control" : "name missing or WhatsApp not installed");
            return;
        }
        getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> {
            if (!service.openSearch(pkg)) { done(call, false, "WhatsApp search button not found. Phone must be unlocked."); return; }
            h.postDelayed(() -> {
                if (!service.typeSearch(pkg, name)) { done(call, false, "could not type in WhatsApp search"); return; }
                h.postDelayed(() -> waitResults(call, service, pkg, name, h, 4), 1800);
            }, 1000);
        }, 2500);
    }

    // nateeje der se aayein to dobara dekho
    private void waitResults(PluginCall call, EraAccessibilityService service, String pkg, String name,
            Handler h, int tries) {
        if (tries > 1 && service.results(pkg, name).isEmpty())
            h.postDelayed(() -> waitResults(call, service, pkg, name, h, tries - 1), 900);
        else pickResult(call, service, pkg, name, h);
    }

    private android.content.SharedPreferences names() {
        return getContext().getSharedPreferences("era_names", 0);
    }

    // jis naam par ERA ne poocha tha
    private String asked = "";

    private String remembered(String said) {
        return names().getString(EraAccessibilityService.plain(said), null);
    }

    // sahi naam mil jaye to khali; warna 1-2 haraf ke farq wale contacts
    private String closeNames(String said) {
        java.util.LinkedHashSet<String> close = new java.util.LinkedHashSet<>();
        try (android.database.Cursor c = getContext().getContentResolver().query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] { "display_name" }, null, null, "display_name")) {
            while (c != null && c.moveToNext()) {
                String full = c.getString(0);
                if (full == null) continue;
                if (EraAccessibilityService.sameName(full, said)) return "";
                boolean all = true;
                for (String word : said.split("\\s+")) {
                    String w = EraAccessibilityService.plain(word);
                    boolean hit = false;
                    for (String part : full.split("\\s+"))
                        hit |= distance(w, EraAccessibilityService.plain(part)) <= (w.length() <= 4 ? 1 : 2);
                    all &= hit;
                }
                if (all && close.size() < 4) close.add(full);
            }
        }
        return String.join(", ", close);
    }

    // haraf ka farq; aage peeche haraf (Bhai, Bahi) ek ghalati
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++) {
                d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1,
                        d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        return d[a.length()][b.length()];
    }

    @PluginMethod
    public void copyText(PluginCall call) {
        android.content.ClipboardManager board = (android.content.ClipboardManager)
                getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        board.setPrimaryClip(android.content.ClipData.newPlainText("ERA", call.getString("text", "")));
        done(call, true, "Copy ho gaya");
    }

    @PluginMethod
    public void readScreen(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        if (service == null) { done(call, false, "ERA Control is off"); return; }
        String scroll = call.getString("scroll", "none");
        if (!"none".equals(scroll)) service.scroll("down".equals(scroll));
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            String text = service.currentScreen();
            done(call, text != null, text != null ? text : "screen could not be read");
        }, 800);
    }

    // Claude, ChatGPT ya Gemini ko sawal bhejna
    @PluginMethod
    public void askAI(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        String app = call.getString("app", "");
        String pkg = app.equals("claude") ? "com.anthropic.claude"
                : app.equals("chatgpt") ? "com.openai.chatgpt" : "com.google.android.apps.bard";
        if (service == null) { done(call, false, "ERA Control is off"); return; }
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg)
                .putExtra(Intent.EXTRA_TEXT, call.getString("message", ""))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(share);
        } catch (Exception e) {
            done(call, false, app + " app is not installed or did not accept text");
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            boolean sent = service.pressSendAny(pkg);
            done(call, sent, sent ? "Question sent to " + app + ". When the user asks for the answer, call readScreen."
                    : "Text is in " + app + " but Send was not pressed. Ask the user to tap Send.");
        }, 3500);
    }

    @PluginMethod
    public void showDashboard(PluginCall call) {
        front();
        done(call, true, "ERA dashboard brought to front");
    }

    // WhatsApp Updates tab; mine = true to My status bhi kholo
    @PluginMethod
    public void readStatus(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        String pkg = "business".equals(call.getString("app")) ? "com.whatsapp.w4b" : "com.whatsapp";
        Intent i = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (service == null || i == null) { done(call, false, "ERA Control is off or WhatsApp missing"); return; }
        getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Handler h = new Handler(Looper.getMainLooper());
        Runnable read = () -> { String t = service.screenText(pkg); done(call, t != null, t != null ? t : "WhatsApp not visible"); };
        h.postDelayed(() -> {
            if (!service.tap("updates") && !service.tap("status")) { done(call, false, "Updates tab not found"); return; }
            h.postDelayed(() -> {
                if (Boolean.TRUE.equals(call.getBoolean("mine", false)) && service.tap("my status"))
                    // eye wala button: dekhne walon ki list
                    h.postDelayed(() -> { service.tap("view"); h.postDelayed(read, 1500); }, 2000);
                else read.run();
            }, 1500);
        }, 2500);
    }

    private void pickResult(PluginCall call, EraAccessibilityService service, String pkg, String name, Handler h) {
        java.util.List<android.view.accessibility.AccessibilityNodeInfo> found = service.results(pkg, name);
        String message = call.getString("message", "");
        if (found.isEmpty()) {
            done(call, false, "NOT sent. No match in WhatsApp search. Use findContact to get the saved spelling, then try again. Screen shows: " + service.seen(pkg));
            return;
        }
        int chosen = call.getInt("pick", 0) - 1;
        java.util.List<Integer> exact = new java.util.ArrayList<>();
        for (int i = 0; i < found.size(); i++)
            if (EraAccessibilityService.plain(EraAccessibilityService.label(found.get(i)))
                    .equals(EraAccessibilityService.plain(name))) exact.add(i);
        if (chosen < 0 && exact.size() == 1) chosen = exact.get(0);
        // ek hi nateeja ho to sirf kholna theek hai; bhejne se pehle poochna
        if (chosen < 0 && found.size() == 1 && message.isEmpty()) chosen = 0;
        if (chosen < 0 || chosen >= found.size()) {
            asked = call.getString("name", "");
            StringBuilder s = new StringBuilder("NOT sent or opened. Read these to the user and ask which one. Then call again with the same name and pick = its position.\n");
            for (int i = 0; i < Math.min(found.size(), 6); i++) s.append(i + 1).append(". ").append(EraAccessibilityService.label(found.get(i))).append('\n');
            done(call, false, s.toString());
            return;
        }
        String chat = EraAccessibilityService.label(found.get(chosen));
        if (!service.press(found.get(chosen))) { done(call, false, "could not open the chat"); return; }
        // jo user ne bola aur jo contact chuna, hamesha ke liye yaad
        String heard = call.getString("heard", "");
        if (heard.isEmpty() && call.getInt("pick", 0) > 0) heard = call.getString("name", "");
        if (!heard.isEmpty()) names().edit().putString(EraAccessibilityService.plain(heard), chat).apply();
        if (!asked.isEmpty()) {
            names().edit().putString(EraAccessibilityService.plain(asked), chat).apply();
            asked = "";
        }
        if (message.isEmpty()) { done(call, true, "opened chat: " + chat); return; }
        h.postDelayed(() -> {
            // sahi chat khuli ho tabhi bhejo
            String open = service.openChatName();
            if (open != null && EraAccessibilityService.plain(open).equals(EraAccessibilityService.plain(chat))
                    && service.typeHere(message) != null) pressSend(call, chat, pkg, 4);
            else done(call, false, "chat opened but message NOT sent");
        }, 1800);
    }

    @PluginMethod
    public void readSms(PluginCall call) { lookup(call); }

    @PluginMethod
    public void findContact(PluginCall call) { lookup(call); }

    private void lookup(PluginCall call) {
        if (getPermissionState("incoming") == PermissionState.GRANTED) answer(call);
        else requestPermissionForAlias("incoming", call, "lookupResult");
    }

    @PermissionCallback
    private void lookupResult(PluginCall call) {
        if (getPermissionState("incoming") == PermissionState.GRANTED) answer(call);
        else done(call, false, "SMS/Contacts permission is blocked. Tell the user: App settings, three dots, Allow restricted settings, then Permissions, allow SMS and Contacts.");
    }

    private void answer(PluginCall call) {
        boolean sms = "readSms".equals(call.getMethodName());
        StringBuilder out = new StringBuilder();
        String wanted = clean(call.getString("name", ""));
        boolean chat = sms && !wanted.isEmpty();
        java.util.Map<String, String> names = new java.util.HashMap<>();
        Uri uri = sms ? Uri.parse(chat ? "content://sms" : "content://sms/inbox")
                : android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
        String[] cols = sms ? new String[] { "address", "body", "type" } : new String[] { "display_name", "data1" };
        int count = 0;
        try (android.database.Cursor c = getContext().getContentResolver().query(
                uri, cols, null, null, sms ? "date DESC" : "display_name")) {
            while (c != null && count < (chat ? 15 : sms ? 5 : 10) && c.moveToNext()) {
                String a = String.valueOf(c.getString(0)), b = String.valueOf(c.getString(1));
                if (sms) {
                    String who = names.computeIfAbsent(a, this::contactName);
                    // contact ka naam ya number match kare
                    if (chat && !clean(who).contains(wanted) && !(wanted.matches("\\d{7,}")
                            && clean(a).endsWith(wanted.substring(wanted.length() - 7)))) continue;
                    String side = c.getInt(2) == 2 ? "User sent to " : "Received from ";
                    out.append(side).append(who).append(" (").append(a).append("): ").append(b).append("\n");
                } else {
                    if (!clean(a).contains(wanted)) continue;
                    out.append(a).append(": ").append(b).append("\n");
                }
                count++;
            }
            done(call, count > 0, count > 0 ? out.toString() : "nothing found");
        } catch (Exception e) {
            done(call, false, "could not read: " + e.getMessage());
        }
    }

    private String contactName(String number) {
        Uri uri = Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (android.database.Cursor c = getContext().getContentResolver().query(
                uri, new String[] { "display_name" }, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) { }
        return number;
    }

    private static boolean isName(String to) {
        return to.matches(".*\\p{L}.*");
    }

    private static String sound(String s) {
        if (Build.VERSION.SDK_INT >= 29) s = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(s);
        s = clean(s);
        if (s.isEmpty()) return s;
        return (s.substring(0, 1) + s.substring(1).replaceAll("[aeiouyhw]", "")).replaceAll("(.)\\1+", "$1");
    }

    private String[] missing(PluginCall call) {
        java.util.List<String> need = new java.util.ArrayList<>();
        if ("sendSms".equals(call.getMethodName()) && getPermissionState("sms") != PermissionState.GRANTED) need.add("sms");
        if (isName(call.getString("to", "")) && getPermissionState("contacts") != PermissionState.GRANTED) need.add("contacts");
        return need.toArray(new String[0]);
    }

    private void start(PluginCall call) {
        String[] need = missing(call);
        if (need.length == 0) findNumber(call);
        else requestPermissionForAliases(need, call, "permissionResult");
    }

    @PermissionCallback
    private void permissionResult(PluginCall call) {
        if (missing(call).length == 0) findNumber(call);
        else done(call, false, "permission was denied");
    }

    // Naam se number; ek se zyada milen to user chunta hai
    private void findNumber(PluginCall call) {
        front();
        String to = call.getString("to", "").trim();
        if (!isName(to)) {
            // jo number abhi user ne list se chuna
            String picked = offered.remove(to.replaceAll("[^0-9+]", ""));
            deliver(call, picked != null ? picked : to, to, picked != null);
            return;
        }
        boolean[] isExact = { false };
        java.util.List<String[]> found = search(to, isExact);
        if (found.isEmpty()) {
            done(call, false, "no contact with that name; try findContact with a shorter or other spelling (Urdu or English) and ask the user");
        } else if (found.size() == 1) {
            deliver(call, found.get(0)[0], found.get(0)[1], isExact[0]);
        } else {
            done(call, false, choices(found) + "Then call the same tool again with the chosen NUMBER as 'to' and the same message.");
        }
    }

    private final java.util.Map<String, String> offered = new java.util.HashMap<>();

    private String choices(java.util.List<String[]> found) {
        offered.clear();
        StringBuilder s = new StringBuilder("NOT SENT OR OPENED YET. Several matches. Read them to the user with their position and ask: pehla, doosra ya teesra? Wait for the answer.\n");
        for (int i = 0; i < Math.min(found.size(), 6); i++) {
            String number = found.get(i)[1].replaceAll("[^0-9+]", "");
            offered.put(number, found.get(i)[0]);
            s.append(i + 1).append(". ").append(found.get(i)[0]).append(": ").append(number).append('\n');
        }
        return s.toString();
    }

    private java.util.List<String[]> search(String to, boolean[] isExact) {
        java.util.LinkedHashMap<String, String[]> exact = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, String[]> partial = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, String[]> alike = new java.util.LinkedHashMap<>();
        String wanted = clean(to);
        String wantedSound = sound(to);
        try (android.database.Cursor c = getContext().getContentResolver().query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] { "display_name", "data1" }, null, null, "display_name")) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(0);
                String number = c.getString(1);
                if (name == null || number == null) continue;
                boolean allWords = true;
                for (String word : to.split("\\s+")) allWords &= clean(name).contains(clean(word));
                boolean match = clean(name).contains(wanted) || allWords;
                if (!match && !(wantedSound.length() > 1 && sound(name).contains(wantedSound))) continue;
                String digits = number.replaceAll("[^0-9]", "");
                String key = digits.substring(Math.max(0, digits.length() - 10));
                (clean(name).equals(wanted) ? exact : match ? partial : alike).put(key, new String[] { name, number });
            }
        }
        java.util.LinkedHashMap<String, String[]> all = new java.util.LinkedHashMap<>(exact);
        for (java.util.Map.Entry<String, String[]> e : partial.entrySet()) all.putIfAbsent(e.getKey(), e.getValue());
        java.util.List<String[]> found = new java.util.ArrayList<>((all.isEmpty() ? alike : all).values());
        isExact[0] = !exact.isEmpty();
        return found;
    }

    // sure = pakka contact: 5 second baad khud bhej do (Cancel se ruk jata hai)
    private void deliver(PluginCall call, String name, String raw, boolean sure) {
        String number = raw.replaceAll("[^0-9+]", "");
        String text = call.getString("message", "");
        if (number.length() < 3 || text.isEmpty()) {
            done(call, false, "recipient and message are required");
            return;
        }
        boolean wa = "whatsapp".equals(call.getMethodName());
        if (sure) {
            getActivity().runOnUiThread(() -> {
                if (wa) openChat(call, name, number, text);
                else sendText(call, name, number, text);
            });
            return;
        }
        getActivity().runOnUiThread(() -> {
            AlertDialog dialog = new AlertDialog.Builder(getActivity())
                .setTitle((wa ? "WhatsApp: " : "SMS: ") + name + " (" + number + ")")
                .setMessage(text)
                .setPositiveButton("Send", (d, w) -> {
                    if (wa) openChat(call, name, number, text);
                    else sendText(call, name, number, text);
                })
                .setNegativeButton("Cancel", (d, w) -> done(call, false, "user cancelled"))
                .setOnCancelListener(d -> done(call, false, "user cancelled"))
                .create();
            dialog.show();
            if (!sure) return;
            android.os.CountDownTimer timer = new android.os.CountDownTimer(5000, 1000) {
                public void onTick(long ms) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Send (" + (ms / 1000 + 1) + ")");
                }
                public void onFinish() {
                    if (dialog.isShowing()) dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                }
            };
            dialog.setOnDismissListener(d -> timer.cancel());
            timer.start();
        });
    }

    private void sendText(PluginCall call, String name, String number, String text) {
        try {
            SmsManager sms = Build.VERSION.SDK_INT >= 31
                ? getContext().getSystemService(SmsManager.class) : SmsManager.getDefault();
            sms.sendMultipartTextMessage(number, null, sms.divideMessage(text), null, null);
            done(call, true, "SMS message send ho gaya hai. Tell the user this; do not send again.");
        } catch (Exception e) {
            done(call, false, "SMS failed: " + e.getMessage());
        }
    }

    private Boolean dataOn() {
        try {
            return ((TelephonyManager) getContext().getSystemService(Context.TELEPHONY_SERVICE)).isDataEnabled();
        } catch (Exception e) {
            return null;
        }
    }

    @PluginMethod
    public void mobileData(PluginCall call) {
        EraAccessibilityService service = EraAccessibilityService.instance;
        if (service == null) {
            done(call, false, "Accessibility permission is off");
            return;
        }
        boolean want = "on".equals(call.getString("state"));
        Boolean now = dataOn();
        if (now != null && now == want) {
            done(call, true, "mobile data is already " + (want ? "on" : "off"));
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        service.run("quick_settings");
        h.postDelayed(() -> {
            if (!service.tap("mobile data")) {
                done(call, false, "Mobile data tile not found. Ask the user to add it to the first quick settings page.");
                return;
            }
            h.postDelayed(() -> {
                Boolean after = dataOn();
                boolean ok = after != null && after == want;
                if (ok) service.run("back");
                done(call, ok, ok ? "mobile data is now " + (want ? "on" : "off")
                    : "tile tapped but the change is not confirmed; the user should check the screen");
            }, 1500);
        }, 1200);
    }

    private static String international(String raw) {
        String n = raw.replaceAll("[^0-9+]", "");
        if (n.startsWith("+")) return n.substring(1);
        if (n.startsWith("00")) return n.substring(2);
        if (n.startsWith("0")) return "92" + n.substring(1);
        return n.length() == 10 && n.startsWith("3") ? "92" + n : n;
    }

    // WhatsApp chat message ke saath khulti hai; Send user dabata hai
    private void openChat(PluginCall call, String name, String number, String text) {
        String n = international(number);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + n + "?text=" + Uri.encode(text)));
        i.setPackage("business".equals(call.getString("app")) ? "com.whatsapp.w4b" : "com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(i);
            pressSend(call, name, i.getPackage(), 6);
        } catch (android.content.ActivityNotFoundException e) {
            done(call, false, "that WhatsApp app is not installed");
        }
    }

    private void pressSend(PluginCall call, String name, String pkg, int tries) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            EraAccessibilityService service = EraAccessibilityService.instance;
            if (service != null && service.clickSend(pkg)) {
                done(call, true, "WhatsApp message send ho gaya hai. Sent to " + name + ". Tell the user this; do not send again.");
            } else if (service != null && tries > 1) {
                pressSend(call, name, pkg, tries - 1);
            } else {
                done(call, false, "message typed for " + name + " but NOT sent: "
                    + (service == null ? "Accessibility is not running" : "send button not found"));
            }
        }, 1000);
    }
}
