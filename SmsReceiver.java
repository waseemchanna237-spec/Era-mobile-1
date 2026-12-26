package com.era.assistant;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract.PhoneLookup;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import com.getcapacitor.JSObject;

public class SmsReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context context, Intent intent) {
    if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
    SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
    if (parts == null || parts.length == 0) return;

    StringBuilder body = new StringBuilder();
    for (SmsMessage p : parts) body.append(p.getMessageBody());
    String number = parts[0].getOriginatingAddress();
    String sender = name(context, number);

    JSObject sms = new JSObject();
    sms.put("sender", sender);
    sms.put("number", number);
    sms.put("body", body.toString());
    EraControlPlugin.smsIn(sms);

    // Native awaaz: app UI band ho tab bhi chalne ki koshish karti hai
    // OTP / code zor se nahi parhte
    boolean secret = body.toString().matches("(?is).*(otp|code|pin|password).*");
    EraTts.speak(context, sender + " ka naya SMS: " + (secret ? "is mein code hai, screen par dekh lein" : body));
    PendingResult pending = goAsync();
    new Handler(Looper.getMainLooper()).postDelayed(pending::finish, 9000);
  }

  private String name(Context context, String number) {
    if (number == null) return "Unknown";
    Uri uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
    try (Cursor c = context.getContentResolver().query(uri,
        new String[]{PhoneLookup.DISPLAY_NAME}, null, null, null)) {
      if (c != null && c.moveToFirst()) return c.getString(0);
    } catch (Exception ignored) { }
    return number;
  }
}
