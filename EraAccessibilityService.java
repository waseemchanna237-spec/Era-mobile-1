package com.era.assistant;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import com.getcapacitor.JSObject;
import java.util.Locale;

public class EraAccessibilityService extends AccessibilityService {
  private static EraAccessibilityService self;
  private static String targetPkg, channel;
  private static long deadline;
  private static final Handler handler = new Handler(Looper.getMainLooper());

  private static final String[] IDS = {
    "com.whatsapp:id/send", "com.whatsapp.w4b:id/send",
    "com.google.android.apps.messaging:id/send_message_button_icon",
    "com.google.android.apps.messaging:id/send_message_button_container",
    "com.samsung.android.messaging:id/send_button",
    "com.android.mms:id/send_button"
  };

  static boolean isRunning() { return self != null; }

  // Button sirf tab dabta hai jab ERA ne khud arm kiya ho
  static void arm(String pkg, String ch) {
    disarm();
    targetPkg = pkg;
    channel = ch;
    deadline = SystemClock.uptimeMillis() + 10000;
    handler.postDelayed(EraAccessibilityService::tick, 900);
  }

  static void disarm() {
    handler.removeCallbacksAndMessages(null);
    deadline = 0;
  }

  private static void tick() {
    if (deadline == 0 || self == null) return;
    if (SystemClock.uptimeMillis() > deadline) { finish(false); return; }
    AccessibilityNodeInfo root = self.getRootInActiveWindow();
    if (root != null && targetPkg != null && root.getPackageName() != null
        && targetPkg.contentEquals(root.getPackageName())) {
      AccessibilityNodeInfo send = find(root);
      if (send != null && click(send)) { finish(true); return; }
    }
    handler.postDelayed(EraAccessibilityService::tick, 500);
  }

  private static AccessibilityNodeInfo find(AccessibilityNodeInfo root) {
    for (String id : IDS)
      for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(id))
        if (n.isVisibleToUser()) return n;
    return byLabel(root);
  }

  private static AccessibilityNodeInfo byLabel(AccessibilityNodeInfo n) {
    if (n == null) return null;
    if (n.isVisibleToUser() && !n.isEditable()
        && (isSend(n.getContentDescription()) || isSend(n.getText()))) return n;
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo found = byLabel(n.getChild(i));
      if (found != null) return found;
    }
    return null;
  }

  private static boolean isSend(CharSequence cs) {
    if (cs == null) return false;
    String s = cs.toString().trim().toLowerCase(Locale.ROOT);
    return s.equals("send") || s.equals("send sms") || s.equals("send message");
  }

  private static boolean click(AccessibilityNodeInfo n) {
    while (n != null) {
      if (n.isClickable() && n.isEnabled())
        return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
      n = n.getParent();
    }
    return false;
  }

  private static void finish(boolean sent) {
    disarm();
    JSObject r = new JSObject();
    r.put("sent", sent);
    r.put("channel", channel);
    EraPlugin.emit("sendResult", r);
  }

  @Override protected void onServiceConnected() { self = this; }
  @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
  @Override public void onInterrupt() { }
  @Override public void onDestroy() { disarm(); self = null; super.onDestroy(); }
}
