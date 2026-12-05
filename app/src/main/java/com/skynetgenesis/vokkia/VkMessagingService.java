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

import org.json.JSONArray;
import org.json.JSONObject;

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
        String quien = Prefs.nombre(this, topic);
        if (quien == null) quien = TinodeNativo.nombre(this, topic, 2500);
        mostrarLlamada(this, topic, "true".equals(d.get("aonly")), quien);
      } else {
        terminarLlamada(this);
      }
      return;
    }
    if (!"msg".equals(d.get("what"))) return;
    if ("true".equals(d.get("silent"))) return;
    String from = d.get("xfrom");
    // Mis propios mensajes (enviados desde otro equipo) no se avisan.
    JSONObject ses = Prefs.sesion(this);
    if (ses != null && from != null && from.equals(ses.optString("u"))) return;
    int seq = 0;
    try { seq = Integer.parseInt(d.get("seq")); } catch (Exception ignored) { }
    TinodeNativo.Resultado r = TinodeNativo.traer(this, topic, from, seq, 8000);
    String nombre = r != null && r.nombre != null ? r.nombre
        : Prefs.nombre(this, topic != null && topic.startsWith("grp") ? from : topic);
    String grupo = r != null && r.grupo != null ? r.grupo
        : (topic != null && topic.startsWith("grp") ? Prefs.nombre(this, topic) : null);
    String texto = r != null && r.texto != null && !r.texto.isEmpty() ? r.texto : null;
    if (texto == null) {
      String c = d.get("content");
      texto = (c != null && !c.isEmpty() && !c.contains("🔒")) ? c : "Mensaje nuevo";
    }
    mostrarMensaje(topic, nombre, grupo, texto);
  }

  static Intent abrirApp(Context c, String query) {
    Intent i = new Intent(c, LauncherActivity.class);
    i.setAction(Intent.ACTION_VIEW);
    i.setData(Uri.parse("https://vokkia.com/" + (query == null ? "" : query)));
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return i;
  }

  private void mostrarMensaje(String topic, String nombre, String grupo, String texto) {
    Application.crearCanales(this);
    if (topic == null) topic = "vk";
    if (nombre == null) nombre = "Vokkia";
    // Se juntan los mensajes del mismo chat en un solo aviso, como en las apps de mensajería.
    JSONArray h = Prefs.historial(this, topic);
    try {
      h.put(new JSONObject().put("n", nombre).put("t", texto).put("ts", System.currentTimeMillis()));
      while (h.length() > 8) h.remove(0);
    } catch (Exception ignored) { }
    Prefs.setHistorial(this, topic, h);

    Person yo = new Person.Builder().setName("Usted").build();
    NotificationCompat.MessagingStyle st = new NotificationCompat.MessagingStyle(yo);
    if (grupo != null) { st.setConversationTitle(grupo); st.setGroupConversation(true); }
    for (int i = 0; i < h.length(); i++) {
      JSONObject o = h.optJSONObject(i);
      if (o == null) continue;
      st.addMessage(o.optString("t"), o.optLong("ts"), new Person.Builder().setName(o.optString("n")).build());
    }
    PendingIntent pi = PendingIntent.getActivity(this, topic.hashCode(),
        abrirApp(this, "?chat=" + Uri.encode(topic)),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification n = new NotificationCompat.Builder(this, Application.CH_MSGS)
        .setSmallIcon(R.drawable.ic_notification_icon)
        .setColor(0xFF0B8F7A)
        .setContentTitle(grupo != null ? grupo : nombre)
        .setContentText(grupo != null ? nombre + ": " + texto : texto)
        .setStyle(st)
        .setWhen(System.currentTimeMillis())
        .setShowWhen(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .setContentIntent(pi)
        .build();
    try {
      NotificationManagerCompat.from(this).notify(topic, 1, n);
    } catch (SecurityException ignored) { }
  }

  static void mostrarLlamada(Context c, String topic, boolean soloVoz, String quien) {
    Application.crearCanales(c);
    String titulo = soloVoz ? "Llamada entrante" : "Videollamada entrante";

    Intent full = new Intent(c, IncomingCallActivity.class)
        .putExtra("topic", topic).putExtra("voz", soloVoz).putExtra("quien", quien)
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

    Person persona = new Person.Builder().setName(quien != null ? quien : "Vokkia · " + titulo).setImportant(true).build();

    NotificationCompat.Builder b = new NotificationCompat.Builder(c, Application.CH_CALLS)
        .setSmallIcon(R.drawable.ic_notification_icon)
        .setColor(0xFF0B8F7A)
        .setContentTitle(quien != null ? quien : titulo)
        .setContentText(quien != null ? titulo : "Toque para contestar")
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setAutoCancel(false)
        .setTimeoutAfter(45000)
        .setFullScreenIntent(fullPi, true)
        .setContentIntent(fullPi)
        .setStyle(NotificationCompat.CallStyle.forIncomingCall(persona, decPi, ansPi));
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
