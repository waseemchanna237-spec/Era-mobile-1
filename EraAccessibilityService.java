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

  // Chat sirf likhe hue naam se kholo, photo par kabhi nahi
  boolean openChat(String name) {
    return click(findName(getRootInActiveWindow(), name.toLowerCase(Locale.ROOT)));
  }

  private AccessibilityNodeInfo findName(AccessibilityNodeInfo n, String word) {
    if (n == null) return null;
    if (n.isVisibleToUser() && !n.isEditable() && matches(n.getText(), word, false)) return n;
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo found = findName(n.getChild(i), word);
      if (found != null) return found;
    }
    return null;
  }

  // List ko neeche scroll karo
  boolean scrollDown() { return scroll(getRootInActiveWindow()); }

  private boolean scroll(AccessibilityNodeInfo n) {
    if (n == null) return false;
    String type = String.valueOf(n.getClassName());
    if (n.isScrollable() && (type.contains("RecyclerView") || type.contains("ListView"))
        && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true;
    for (int i = 0; i < n.getChildCount(); i++) if (scroll(n.getChild(i))) return true;
    return false;
  }

  // Khuli hui WhatsApp chat ka naam; chat khuli na ho to null
  String openChatName() {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || root.getPackageName() == null) return null;
    String pkg = root.getPackageName().toString();
    if (!pkg.equals("com.whatsapp") && !pkg.equals("com.whatsapp.w4b")) return null;
    for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/conversation_contact_name"))
      if (n.getText() != null) return n.getText().toString();
    return null;
  }

  // Message box mein likhna
  String typeHere(String text) {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || openChatName() == null) return null;
    String pkg = root.getPackageName().toString();
    for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/entry")) {
      android.os.Bundle args = new android.os.Bundle();
      args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
      if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return pkg;
    }
    return null;
  }

  // Screen par jo likha hai wo parhna (sirf maangi gayi app)
  String screenText(String pkg) {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return null;
    StringBuilder out = new StringBuilder();
    collect(root, pkg, out);
    return out.length() > 3000 ? out.substring(out.length() - 3000) : out.toString();
  }

  private void collect(AccessibilityNodeInfo n, String pkg, StringBuilder out) {
    if (n == null) return;
    CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
    if (n.isVisibleToUser() && !n.isEditable() && t != null && t.length() > 0) {
      if ((pkg + ":id/message_text").equals(n.getViewIdResourceName())) {
        android.graphics.Rect r = new android.graphics.Rect();
        n.getBoundsInScreen(r);
        int width = getResources().getDisplayMetrics().widthPixels;
        out.append(width - r.right < r.left ? "Me: " : "Them: ");
      }
      out.append(t).append('\n');
    }
    for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), pkg, out);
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
