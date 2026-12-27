package com.era.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import java.util.*;

public class EraApps {
  // bank aur wallet apps hamesha band
  private static final String[] BANKS = { "bank", "wallet", "paisa", "jazzcash", "sadapay", "nayapay", "paypal",
      "binance", "hbl", "ubl", "meezan", "mcb", "alfalah", "allied", "konnect", "zindigi", "upaisa", "pay" };

  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("era_apps", 0); }

  static boolean bank(Context c, String pkg) {
    String s = pkg;
    try {
      PackageManager pm = c.getPackageManager();
      s += " " + pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
    } catch (Exception ignored) { }
    s = s.toLowerCase(Locale.ROOT);
    for (String w : BANKS) if (s.contains(w)) return true;
    return false;
  }

  static boolean allowed(Context c, String pkg) {
    return !bank(c, pkg) && prefs(c).getBoolean(pkg, false);
  }

  static void show(Activity a) {
    PackageManager pm = a.getPackageManager();
    Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    TreeMap<String, String> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
      String p = r.activityInfo.packageName;
      if (!p.equals(a.getPackageName()) && !bank(a, p)) apps.put(r.loadLabel(pm) + "  (" + p + ")", p);
    }
    String[] names = apps.keySet().toArray(new String[0]);
    int dp = (int) a.getResources().getDisplayMetrics().density;
    android.widget.LinearLayout list = new android.widget.LinearLayout(a);
    list.setOrientation(android.widget.LinearLayout.VERTICAL);
    for (String key : names) {
      String p = apps.get(key);
      android.widget.Switch sw = new android.widget.Switch(a);
      sw.setText(key.substring(0, key.lastIndexOf("  (")));
      sw.setTextOn("ON");
      sw.setTextOff("OFF");
      sw.setShowText(true);
      sw.setPadding(16 * dp, 10 * dp, 16 * dp, 10 * dp);
      try {
        android.graphics.drawable.Drawable icon = pm.getApplicationIcon(p);
        icon.setBounds(0, 0, 36 * dp, 36 * dp);
        sw.setCompoundDrawables(icon, null, null, null);
        sw.setCompoundDrawablePadding(12 * dp);
      } catch (Exception ignored) { }
      sw.setChecked(allowed(a, p));
      sw.setOnCheckedChangeListener((v, on) -> prefs(a).edit().putBoolean(p, on).apply());
      list.addView(sw);
    }
    android.widget.ScrollView scroll = new android.widget.ScrollView(a);
    scroll.addView(list);
    new AlertDialog.Builder(a).setTitle("ERA kis app ko control kare?")
        .setView(scroll)
        .setPositiveButton("Ho gaya", null)
        .setNeutralButton("Notification access", (d, i) ->
            a.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
        .show();
  }
}
