package com.era.assistant;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.provider.Telephony;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;
import java.util.*;

@CapacitorPlugin(name = "Era", permissions = {
  @Permission(alias = "era", strings = {Manifest.permission.READ_CONTACTS,
      Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS})
})
public class EraPlugin extends Plugin {
  private static EraPlugin instance;

  @Override public void load() { instance = this; }

  static void emit(String event, JSObject data) {
    if (instance != null) instance.notifyListeners(event, data, true);
  }

  static String normalize(String raw) {
    if (raw == null) return "";
    String n = raw.replaceAll("[^0-9+]", "");
    if (n.startsWith("00")) n = "+" + n.substring(2);
    if (n.matches("03\\d{9}")) return "+92" + n.substring(1);
    if (n.matches("3\\d{9}")) return "+92" + n;
    if (n.matches("92\\d{10}")) return "+" + n;
    return n.replaceFirst("^\\+920", "+92");
  }

  @PluginMethod public void ensurePermissions(PluginCall call) {
    if (getPermissionState("era") == PermissionState.GRANTED) done(call);
    else requestPermissionForAlias("era", call, "permsDone");
  }

  @PermissionCallback private void permsDone(PluginCall call) {
    if (getPermissionState("era") == PermissionState.GRANTED) done(call);
    else call.reject("Contacts/SMS permission allow karein (Settings > Apps > ERA)");
  }

  private void done(PluginCall call) {
    JSObject r = new JSObject();
    r.put("accessibility", EraAccessibilityService.isRunning());
    call.resolve(r);
  }

  @PluginMethod public void openAccessibilitySettings(PluginCall call) {
    getActivity().startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    call.resolve();
  }

  @PluginMethod public void searchContacts(PluginCall call) {
    String q = call.getString("query", "").trim().toLowerCase(Locale.ROOT);
    JSArray list = new JSArray();
    Set<String> seen = new HashSet<>();
    if (!q.isEmpty()) {
      try (Cursor c = getContext().getContentResolver().query(Phone.CONTENT_URI,
          new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, Phone.DISPLAY_NAME)) {
        while (c != null && c.moveToNext()) {
          String name = c.getString(0), num = normalize(c.getString(1));
          if (name == null || num.isEmpty()) continue;
          if (name.toLowerCase(Locale.ROOT).contains(q) && seen.add(num)) {
            JSObject o = new JSObject();
            o.put("name", name);
            o.put("number", num);
            list.put(o);
          }
        }
      } catch (SecurityException e) {
        call.reject("READ_CONTACTS permission nahi hai");
        return;
      }
    }
    JSObject r = new JSObject();
    r.put("contacts", list);
    call.resolve(r);
  }

  @PluginMethod public void openChat(PluginCall call) {
    String number = normalize(call.getString("number", ""));
    String text = call.getString("text", "");
    String channel = call.getString("channel", "sms");
    boolean autoSend = !text.isEmpty();
    if (number.isEmpty()) { call.reject("Number nahi mila"); return; }
    if (autoSend && !EraAccessibilityService.isRunning()) {
      call.reject("ERA Accessibility Service on karein");
      return;
    }
    Intent i;
    String pkg;
    if (channel.equals("whatsapp")) {
      pkg = installed("com.whatsapp") ? "com.whatsapp" : "com.whatsapp.w4b";
      i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/"
          + number.replace("+", "") + "?text=" + Uri.encode(text)));
    } else {
      pkg = Telephony.Sms.getDefaultSmsPackage(getContext());
      i = new Intent(Intent.ACTION_VIEW, Uri.parse("sms:" + number));
      i.putExtra("sms_body", text);
    }
    if (pkg != null) i.setPackage(pkg);
    try {
      if (autoSend) EraAccessibilityService.arm(pkg, channel);
      getActivity().startActivity(i);
      call.resolve();
    } catch (Exception e) {
      EraAccessibilityService.disarm();
      call.reject("Chat open nahi hui: " + e.getMessage());
    }
  }

  private boolean installed(String pkg) {
    return getContext().getPackageManager().getLaunchIntentForPackage(pkg) != null;
  }

  @PluginMethod public void speak(PluginCall call) {
    EraTts.speak(getContext(), call.getString("text", ""));
    call.resolve();
  }
}
