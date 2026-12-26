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
    @Permission(alias = "sms", strings = { Manifest.permission.SEND_SMS }),
    @Permission(alias = "contacts", strings = { Manifest.permission.READ_CONTACTS })
})
public class EraControlPlugin extends Plugin {

    private void done(PluginCall call, boolean ok, String message) {
        JSObject r = new JSObject();
        r.put("ok", ok);
        r.put("message", message);
        call.resolve(r);
    }

    @PluginMethod
    public void status(PluginCall call) {
        JSObject r = new JSObject();
        r.put("accessibility", EraAccessibilityService.instance != null);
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

    private static boolean isName(String to) {
        return to.matches(".*\\p{L}.*");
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
        String to = call.getString("to", "").trim();
        if (!isName(to)) {
            deliver(call, to, to);
            return;
        }
        java.util.LinkedHashMap<String, String[]> exact = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, String[]> partial = new java.util.LinkedHashMap<>();
        String wanted = clean(to);
        try (android.database.Cursor c = getContext().getContentResolver().query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] { "display_name", "data1" }, null, null, "display_name")) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(0);
                String number = c.getString(1);
                if (name == null || number == null || !clean(name).contains(wanted)) continue;
                String digits = number.replaceAll("[^0-9]", "");
                String key = digits.substring(Math.max(0, digits.length() - 10));
                (clean(name).equals(wanted) ? exact : partial).put(key, new String[] { name, number });
            }
        }
        java.util.List<String[]> found = new java.util.ArrayList<>((exact.isEmpty() ? partial : exact).values());
        if (found.isEmpty()) {
            done(call, false, "no contact with that name; try the other spelling (Urdu or English) or ask the user");
        } else if (found.size() == 1) {
            deliver(call, found.get(0)[0], found.get(0)[1]);
        } else {
            String[] items = new String[Math.min(found.size(), 10)];
            for (int i = 0; i < items.length; i++) items[i] = found.get(i)[0] + "\n" + found.get(i)[1];
            getActivity().runOnUiThread(() -> new AlertDialog.Builder(getActivity())
                .setTitle("Kaun sa contact?")
                .setItems(items, (d, i) -> deliver(call, found.get(i)[0], found.get(i)[1]))
                .setOnCancelListener(d -> done(call, false, "user cancelled"))
                .show());
        }
    }

    private void deliver(PluginCall call, String name, String raw) {
        String number = raw.replaceAll("[^0-9+]", "");
        String text = call.getString("message", "");
        if (number.length() < 3 || text.isEmpty()) {
            done(call, false, "recipient and message are required");
            return;
        }
        if ("whatsapp".equals(call.getMethodName())) {
            openChat(call, name, number, text);
            return;
        }
        getActivity().runOnUiThread(() -> new AlertDialog.Builder(getActivity())
            .setTitle("SMS bhejein? " + name + " (" + number + ")")
            .setMessage(text)
            .setPositiveButton("Send", (d, w) -> {
                try {
                    SmsManager sms = Build.VERSION.SDK_INT >= 31
                        ? getContext().getSystemService(SmsManager.class) : SmsManager.getDefault();
                    sms.sendMultipartTextMessage(number, null, sms.divideMessage(text), null, null);
                    done(call, true, "SMS to " + name + " handed to the phone for sending");
                } catch (Exception e) {
                    done(call, false, "SMS failed: " + e.getMessage());
                }
            })
            .setNegativeButton("Cancel", (d, w) -> done(call, false, "user cancelled the SMS"))
            .setOnCancelListener(d -> done(call, false, "user cancelled the SMS"))
            .show());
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

    // WhatsApp chat message ke saath khulti hai; Send user dabata hai
    private void openChat(PluginCall call, String name, String number, String text) {
        String n = number.replace("+", "");
        if (!number.startsWith("+")) {
            if (n.startsWith("00")) n = n.substring(2);
            else if (n.startsWith("0")) n = "92" + n.substring(1);
        }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + n + "?text=" + Uri.encode(text)));
        i.setPackage("business".equals(call.getString("app")) ? "com.whatsapp.w4b" : "com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(i);
            done(call, true, "chat with " + name + " opened with the message typed; NOT sent yet, the user must press send");
        } catch (android.content.ActivityNotFoundException e) {
            done(call, false, "that WhatsApp app is not installed");
        }
    }
}
