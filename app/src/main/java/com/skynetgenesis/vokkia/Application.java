package com.skynetgenesis.vokkia;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import com.google.firebase.messaging.FirebaseMessaging;

public class Application extends android.app.Application {
  public static final String CH_CALLS = "vk_llamadas";
  public static final String CH_MSGS = "vk_mensajes";

  @Override
  public void onCreate() {
    super.onCreate();
    crearCanales(this);
    try {
      FirebaseMessaging.getInstance().getToken().addOnSuccessListener(t -> Prefs.setToken(this, t));
    } catch (Exception ignored) { }
  }

  static void crearCanales(Context c) {
    if (Build.VERSION.SDK_INT < 26) return;
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    if (nm.getNotificationChannel(CH_CALLS) == null) {
      NotificationChannel ch = new NotificationChannel(CH_CALLS, "Llamadas", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Timbre de llamadas entrantes");
      ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
          new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
      ch.enableVibration(true);
      ch.setVibrationPattern(new long[]{0, 1000, 800, 1000, 800});
      ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
      ch.setBypassDnd(false);
      nm.createNotificationChannel(ch);
    }
    if (nm.getNotificationChannel(CH_MSGS) == null) {
      NotificationChannel ch = new NotificationChannel(CH_MSGS, "Mensajes", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Mensajes nuevos");
      ch.enableVibration(true);
      nm.createNotificationChannel(ch);
    }
  }
}
