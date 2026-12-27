package com.era.assistant;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class EraNotifyService extends NotificationListenerService {
  private String last = "";
  private long at = 0;

  @Override public void onNotificationPosted(StatusBarNotification n) {
    String pkg = n.getPackageName();
    Notification note = n.getNotification();
    if (n.isOngoing() || (note.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || !EraApps.allowed(this, pkg)) return;
    CharSequence title = note.extras.getCharSequence(Notification.EXTRA_TITLE);
    if (title == null) return;
    String app = pkg;
    try { app = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
    catch (Exception ignored) { }
    // sirf bhejne wale ka naam, message ya code nahi
    String say = app + " par " + title.toString().replaceAll("\\d{4,}", "") + " ki notification aayi hai";
    long now = System.currentTimeMillis();
    if (say.equals(last) && now - at < 15000) return;
    last = say;
    at = now;
    EraTts.speak(this, say);
  }
}
