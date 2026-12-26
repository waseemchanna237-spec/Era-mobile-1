package com.era.assistant;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

public class EraAccessibilityService extends AccessibilityService {
  static EraAccessibilityService instance;

  @Override protected void onServiceConnected() { instance = this; }
  @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
  @Override public void onInterrupt() { }
  @Override public void onDestroy() { instance = null; super.onDestroy(); }

  boolean run(String action) {
    switch (action) {
      case "back": return performGlobalAction(GLOBAL_ACTION_BACK);
      case "home": return performGlobalAction(GLOBAL_ACTION_HOME);
      case "recents": return performGlobalAction(GLOBAL_ACTION_RECENTS);
      case "notifications": return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
      case "quick_settings": return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
      default: return false;
    }
  }

  // Quick settings tile waghera: naam ka hissa bhi chalega
  boolean tap(String label) {
    return click(find(getRootInActiveWindow(), label.toLowerCase(Locale.ROOT), false));
  }

  // Send button: pehle ID, phir "Send" text/description. Sirf us app mein jo maangi gayi
  boolean clickSend(String pkg) {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return false;
    for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/send"))
      if (click(n)) return true;
    return click(find(root, "send", true));
  }

  private AccessibilityNodeInfo find(AccessibilityNodeInfo n, String word, boolean exact) {
    if (n == null) return null;
    if (n.isVisibleToUser() && !n.isEditable()
        && (matches(n.getText(), word, exact) || matches(n.getContentDescription(), word, exact))) return n;
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo found = find(n.getChild(i), word, exact);
      if (found != null) return found;
    }
    return null;
  }

  private boolean matches(CharSequence cs, String word, boolean exact) {
    if (cs == null) return false;
    String s = cs.toString().trim().toLowerCase(Locale.ROOT);
    return exact ? s.equals(word) : s.contains(word);
  }

  private boolean click(AccessibilityNodeInfo n) {
    while (n != null) {
      if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
      n = n.getParent();
    }
    return false;
  }
}
