package com.skynetgenesis.vokkia;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class VkMessagingService extends FirebaseMessagingService {
  static final int CALL_ID = 4711;

  @Override
  public void onNewToken(String token) {
    Prefs.setToken(this, token);
  }

  @Override
  public void onMessageReceived(RemoteMessage msg) {
    Map<String, String> d = msg.getData();
    if (d == null || d.isEmpty()) return;
    String topic = d.get("topic");
    String webrtc = d.get("webrtc");
    if (webrtc != null && !webrtc.isEmpty()) {
      // En chats 1 a 1 el "topic" del aviso es la otra persona. Si la llamada la inicio yo,
      // topic (a quien llamo) != xfrom (yo): no debe timbrar en mi propio telefono.
      String from = d.get("xfrom");
      boolean propia = topic != null && topic.startsWith("usr") && from != null && !from.equals(topic);
      if (propia) return;
      if ("started".equals(webrtc) && d.get("replace") == null) {
        mostrarLlamada(this, topic, "true".equals(d.get("aonly")));
      } else {
        terminarLlamada(this);
      }
      return;
    }
    if (!"msg".equals(d.get("what"))) return;
    if ("true".equals(d.get("silent"))) return;
    mostrarMensaje(topic);
  }

  static Intent abrirApp(Context c, String query) {
    Intent i = new Intent(c, LauncherActivity.class);
    i.setAction(Intent.ACTION_VIEW);
    i.setData(Uri.parse("https://vokkia.com/" + (query == null ? "" : query)));
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return i;
  }

  private void mostrarMensaje(String topic) {
    Application.crearCanales(this);
    PendingIntent pi = PendingIntent.getActivity(this, 2, abrirApp(this, null),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification n = new NotificationCompat.Builder(this, Application.CH_MSGS)
        .setSmallIcon(R.drawable.ic_notification_icon)
        .setColor(0xFF0B8F7A)
        .setContentTitle("Vokkia")
        .setContentText("Tiene un mensaje nuevo")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .setContentIntent(pi)
        .build();
    try {
      NotificationManagerCompat.from(this).notify(topic == null ? "vk" : topic, 1, n);
    } catch (SecurityException ignored) { }
  }

  static void mostrarLlamada(Context c, String topic, boolean soloVoz) {
    Application.crearCanales(c);
    String titulo = soloVoz ? "Llamada entrante" : "Videollamada entrante";

    Intent full = new Intent(c, IncomingCallActivity.class)
        .putExtra("topic", topic).putExtra("voz", soloVoz)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
    PendingIntent fullPi = PendingIntent.getActivity(c, 10, full,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    Intent ans = new Intent(c, IncomingCallActivity.class)
        .setAction(IncomingCallActivity.ACCION_CONTESTAR)
        .putExtra("topic", topic).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent ansPi = PendingIntent.getActivity(c, 11, ans,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    Intent dec = new Intent(c, CallActionReceiver.class).setAction(CallActionReceiver.ACCION_RECHAZAR);
    PendingIntent decPi = PendingIntent.getBroadcast(c, 12, dec,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    Person quien = new Person.Builder().setName("Vokkia · " + titulo).setImportant(true).build();

    NotificationCompat.Builder b = new NotificationCompat.Builder(c, Application.CH_CALLS)
        .setSmallIcon(R.drawable.ic_notification_icon)
        .setColor(0xFF0B8F7A)
        .setContentTitle(titulo)
        .setContentText("Toque para contestar")
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setAutoCancel(false)
        .setTimeoutAfter(45000)
        .setFullScreenIntent(fullPi, true)
        .setContentIntent(fullPi)
        .setStyle(NotificationCompat.CallStyle.forIncomingCall(quien, decPi, ansPi));
    Notification n = b.build();
    n.flags |= Notification.FLAG_INSISTENT;
    try {
      NotificationManagerCompat.from(c).notify(CALL_ID, n);
    } catch (SecurityException ignored) { }
  }

  static void terminarLlamada(Context c) {
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    nm.cancel(CALL_ID);
    c.sendBroadcast(new Intent(IncomingCallActivity.ACCION_CERRAR).setPackage(c.getPackageName()));
  }
}
