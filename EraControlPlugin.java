package com.era.assistant;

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

@CapacitorPlugin(name = "EraControl")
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
}
