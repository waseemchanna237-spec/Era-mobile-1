package com.era.assistant;

import android.app.Notification;
import android.content.SharedPreferences;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import java.util.*;
import java.util.regex.Pattern;

public class EraNotifyService extends NotificationListenerService {
  private static final Pattern SECRET = Pattern.compile("(?i)\\b(otp|code|pin|password|cvv|tan)\\b|\\d(?:[\\s-]?\\d){3,}");

  @Override public void onNotificationPosted(StatusBarNotification n) {
    String pkg = n.getPackageName();
    Notification note = n.getNotification();
    if (n.isOngoing() || (note.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || !EraApps.allowed(this, pkg)) return;
    CharSequence t = note.extras.getCharSequence(Notification.EXTRA_TITLE);
    if (t == null) return;
    String title = t.toString().replaceAll("\\d{4,}", "");
    String app = pkg;
    try { app = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
    catch (Exception ignored) { }

    if (!pkg.equals("com.whatsapp") && !pkg.equals("com.whatsapp.w4b")) {
      if (fresh(pkg + "|" + title + "|" + note.when)) EraTts.speak(this, app + " par " + title + " ki notification aayi hai");
      return;
    }

    NotificationCompat.MessagingStyle style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(note);
    if (style == null) {
      CharSequence body = note.extras.getCharSequence(Notification.EXTRA_TEXT);
      if (fresh(pkg + "|" + title + "|" + body + "|" + note.when)) say(app, title, body);
      return;
    }
    for (NotificationCompat.MessagingStyle.Message m : style.getMessages()) {
      // apne bheje hue aur purane message nahi
      if (m.getPerson() == null || m.getTimestamp() < System.currentTimeMillis() - 120000) continue;
      String who = String.valueOf(m.getPerson().getName()).replaceAll("\\d{4,}", "");
      CharSequence group = style.getConversationTitle();
      if (group != null && !group.toString().equals(who)) who = who + ", group " + group;
      if (fresh(pkg + "|" + who + "|" + m.getText() + "|" + m.getTimestamp())) say(app, who, m.getText());
    }
  }

  private void say(String app, String who, CharSequence body) {
    String text = body == null ? "" : body.toString();
    if (text.isEmpty()) text = "naya message";
    else if (SECRET.matcher(text).find()) text = "is mein code ya number hai, khud dekh lein";
    EraTts.speak(this, app + " par " + who + ": " + text);
  }

  // jo ek dafa suna diya, app restart ke baad bhi dobara nahi
  private boolean fresh(String key) {
    SharedPreferences p = getSharedPreferences("era_seen", 0);
    String id = Integer.toHexString(key.hashCode());
    String seen = p.getString("ids", ",");
    if (seen.contains("," + id + ",")) return false;
    seen += id + ",";
    if (seen.length() > 4000) seen = seen.substring(seen.indexOf(',', 2000));
    p.edit().putString("ids", seen).apply();
    return true;
  }
}
