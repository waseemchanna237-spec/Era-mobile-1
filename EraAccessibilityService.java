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

  // sirf ijazat wali app ki screen
  private boolean ok(AccessibilityNodeInfo r) {
    if (r == null || r.getPackageName() == null) return false;
    String p = r.getPackageName().toString();
    return p.contains("providers.media") || p.contains("documentsui") || p.contains("photopicker") || p.equals("com.android.systemui") || p.equals(getPackageName()) || EraApps.allowed(this, p);
  }

  @Override public AccessibilityNodeInfo getRootInActiveWindow() {
    AccessibilityNodeInfo r = super.getRootInActiveWindow();
    return ok(r) ? r : null;
  }

  boolean tapAny(String label) {
    String word = label.toLowerCase(Locale.ROOT);
    AccessibilityNodeInfo n = find(getRootInActiveWindow(), word, true);
    if (n == null) n = find(getRootInActiveWindow(), word, false);
    return click(n);
  }

  boolean typeAny(String text) {
    AccessibilityNodeInfo box = editable(getRootInActiveWindow());
    if (box == null) return false;
    android.os.Bundle args = new android.os.Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
    return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
  }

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

  private AccessibilityNodeInfo rootOf(String pkg) {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root != null && root.getPackageName() != null && pkg.contentEquals(root.getPackageName())) return root;
    for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
      AccessibilityNodeInfo r = w.getRoot();
      if (ok(r) && pkg.contentEquals(r.getPackageName())) return r;
    }
    return null;
  }

  // WhatsApp ka search button dabao
  boolean openSearch(String pkg) {
    AccessibilityNodeInfo root = rootOf(pkg);
    if (root == null) return false;
    for (String id : new String[] { "my_search_bar", "menuitem_search", "search_bar_inner_layout" })
      for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id))
        if (click(n)) return true;
    return click(find(root, "search", false));
  }

  // Search box mein naam likho
  boolean typeSearch(String pkg, String text) {
    AccessibilityNodeInfo box = editable(rootOf(pkg));
    if (box == null) return false;
    android.os.Bundle args = new android.os.Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
    return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
  }

  private AccessibilityNodeInfo editable(AccessibilityNodeInfo n) {
    if (n == null || n.isEditable()) return n;
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo found = editable(n.getChild(i));
      if (found != null) return found;
    }
    return null;
  }

  // Search ke nateeje: pehle naam wali ID, na mile to screen par har likha hua naam
  java.util.List<AccessibilityNodeInfo> results(String pkg, String name) {
    java.util.List<AccessibilityNodeInfo> found = new java.util.ArrayList<>();
    AccessibilityNodeInfo root = rootOf(pkg);
    if (root == null) return found;
    for (String id : new String[] { "conversations_contact_name", "contactpicker_row_name", "contact_name" })
      for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id))
        if (n.isVisibleToUser() && sameName(n.getText(), name)) found.add(n);
    if (found.isEmpty()) scan(root, name, found, new java.util.HashSet<>());
    return found;
  }

  private void scan(AccessibilityNodeInfo n, String name, java.util.List<AccessibilityNodeInfo> found,
      java.util.Set<String> seen) {
    if (n == null) return;
    String id = String.valueOf(n.getViewIdResourceName());
    CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
    if (n.isVisibleToUser() && !n.isEditable() && t != null && t.length() <= 60 && sameName(t, name)
        && !id.contains("msg") && !id.contains("message") && seen.add(plain(t.toString()))) found.add(n);
    for (int i = 0; i < n.getChildCount(); i++) scan(n.getChild(i), name, found, seen);
  }

  // emoji, nishaan aur fancy font ka farq nazar andaz
  static String plain(String s) {
    return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC)
        .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
  }

  static boolean sameName(CharSequence row, String name) {
    if (row == null) return false;
    String r = plain(row.toString());
    boolean any = false;
    for (String word : name.split("\\s+")) {
      String w = plain(word);
      if (w.isEmpty()) continue;
      if (!r.contains(w)) return false;
      any = true;
    }
    return any;
  }

  // na mile to batao ke ERA ko screen par kya dikh raha hai
  String seen(String pkg) {
    AccessibilityNodeInfo root = rootOf(pkg);
    if (root == null) return "WhatsApp window not visible";
    StringBuilder out = new StringBuilder();
    collect(root, pkg, out);
    return out.length() > 300 ? out.substring(0, 300) : out.toString();
  }

  static String label(AccessibilityNodeInfo n) {
    CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
    return t == null ? "" : t.toString();
  }

  boolean pressSendAny(String pkg) {
    AccessibilityNodeInfo root = rootOf(pkg);
    return root != null && click(find(root, "send", false));
  }

  String currentScreen() {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    return root == null || root.getPackageName() == null ? null : screenText(root.getPackageName().toString());
  }

  boolean scroll(boolean down) {
    return move(getRootInActiveWindow(), down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
  }

  private boolean move(AccessibilityNodeInfo n, int action) {
    if (n == null) return false;
    if (n.isScrollable() && !String.valueOf(n.getClassName()).contains("Pager") && n.performAction(action)) return true;
    for (int i = 0; i < n.getChildCount(); i++) if (move(n.getChild(i), action)) return true;
    return false;
  }

  boolean press(AccessibilityNodeInfo n) { return click(n); }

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
