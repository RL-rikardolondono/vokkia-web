package com.skynetgenesis.vokkia;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Conexión corta al servidor de Vokkia desde el teléfono: trae el mensaje que llegó,
 * confirma que se recibió (dos chulitos) y devuelve quién lo envió y qué dice.
 */
final class TinodeNativo {
  private static final String URL =
      "wss://vokkia-servidor.onrender.com/v0/channels?apikey=AQAAAAABAABd6tDq-HyF_XzVFohFUADR";
  private static final JSONObject FIN = new JSONObject();

  static final class Resultado {
    String nombre;   // quién escribe
    String grupo;    // nombre del grupo, si es grupo
    String texto;    // qué dice
  }

  private final LinkedBlockingQueue<JSONObject> cola = new LinkedBlockingQueue<>();
  private WebSocket ws;
  private long limite;

  static Resultado traer(Context c, String topic, String from, int seq, long msMax) {
    JSONObject ses = Prefs.sesion(c);
    if (ses == null || topic == null || seq <= 0) return null;
    long vence = ses.optLong("e", 0);
    if (vence > 0 && vence < System.currentTimeMillis()) return null;
    TinodeNativo t = new TinodeNativo();
    t.limite = System.currentTimeMillis() + msMax;
    try {
      return t.correr(c, ses, topic, from, seq);
    } catch (Exception e) {
      return null;
    } finally {
      try { if (t.ws != null) t.ws.close(1000, null); } catch (Exception ignored) { }
    }
  }

  /** Solo el nombre de la otra persona (para mostrarlo en una llamada). */
  static String nombre(Context c, String topic, long msMax) {
    JSONObject ses = Prefs.sesion(c);
    if (ses == null || topic == null || !topic.startsWith("usr")) return null;
    TinodeNativo t = new TinodeNativo();
    t.limite = System.currentTimeMillis() + msMax;
    try {
      t.ws = new OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).build()
          .newWebSocket(new Request.Builder().url(URL).build(), t.oyente());
      t.enviar(new JSONObject().put("hi", new JSONObject().put("id", "1").put("ver", "0.25")
          .put("ua", "Vokkia-Android/1.4").put("lang", "es-CO").put("platf", "android")));
      if (t.ctrl("1") == null) return null;
      t.enviar(new JSONObject().put("login", new JSONObject().put("id", "2")
          .put("scheme", "token").put("secret", ses.getString("t"))));
      JSONObject lg = t.ctrl("2");
      if (lg == null || lg.optInt("code") >= 300) return null;
      t.enviar(new JSONObject().put("sub", new JSONObject().put("id", "3").put("topic", topic)
          .put("get", new JSONObject().put("what", "desc"))));
      while (true) {
        JSONObject m = t.siguiente();
        if (m == null) return null;
        JSONObject mt = m.optJSONObject("meta");
        if (mt != null && mt.optJSONObject("desc") != null) {
          String n = fn(mt.getJSONObject("desc").optJSONObject("public"));
          if (n != null) Prefs.setNombre(c, topic, n);
          t.enviar(new JSONObject().put("leave", new JSONObject().put("id", "5").put("topic", topic)));
          Thread.sleep(100);
          return n;
        }
      }
    } catch (Exception e) {
      return null;
    } finally {
      try { if (t.ws != null) t.ws.close(1000, null); } catch (Exception ignored) { }
    }
  }

  private WebSocketListener oyente() {
    return new WebSocketListener() {
      @Override public void onMessage(WebSocket w, String txt) {
        try { cola.offer(new JSONObject(txt)); } catch (Exception ignored) { }
      }
      @Override public void onFailure(WebSocket w, Throwable e, Response r) { cola.offer(FIN); }
      @Override public void onClosed(WebSocket w, int code, String reason) { cola.offer(FIN); }
    };
  }

  private Resultado correr(Context c, JSONObject ses, String topic, String from, int seq) throws Exception {
    OkHttpClient cli = new OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).build();
    ws = cli.newWebSocket(new Request.Builder().url(URL).build(), new WebSocketListener() {
      @Override public void onMessage(WebSocket w, String txt) {
        try { cola.offer(new JSONObject(txt)); } catch (Exception ignored) { }
      }
      @Override public void onFailure(WebSocket w, Throwable e, Response r) { cola.offer(FIN); }
      @Override public void onClosed(WebSocket w, int code, String reason) { cola.offer(FIN); }
    });

    enviar(new JSONObject().put("hi", new JSONObject().put("id", "1").put("ver", "0.25")
        .put("ua", "Vokkia-Android/1.4").put("lang", "es-CO").put("platf", "android")));
    if (ctrl("1") == null) return null;

    enviar(new JSONObject().put("login", new JSONObject().put("id", "2")
        .put("scheme", "token").put("secret", ses.getString("t"))));
    JSONObject lg = ctrl("2");
    if (lg == null) return null;
    if (lg.optInt("code") >= 300) {
      if (lg.optInt("code") == 401) Prefs.borrarSesion(c);
      return null;
    }
    String yo = ses.optString("u");
    boolean grupo = topic.startsWith("grp");

    JSONObject get = new JSONObject().put("what", grupo ? "desc sub data" : "desc data")
        .put("data", new JSONObject().put("since", seq).put("before", seq + 1));
    enviar(new JSONObject().put("sub", new JSONObject().put("id", "3").put("topic", topic).put("get", get)));

    Resultado r = new Resultado();
    JSONObject msg = null;
    boolean subOk = false;
    while (true) {
      JSONObject m = siguiente();
      if (m == null) break;
      if (m.has("ctrl")) {
        JSONObject k = m.getJSONObject("ctrl");
        if ("3".equals(k.optString("id"))) {
          if (k.optInt("code") >= 300) return null;
          JSONObject p = k.optJSONObject("params");
          if (p != null && "data".equals(p.optString("what"))) break; // no hay más datos
          subOk = true;
        }
      } else if (m.has("meta")) {
        JSONObject mt = m.getJSONObject("meta");
        JSONObject desc = mt.optJSONObject("desc");
        if (desc != null) {
          String fn = fn(desc.optJSONObject("public"));
          if (grupo) r.grupo = fn; else r.nombre = fn;
        }
        JSONArray subs = mt.optJSONArray("sub");
        if (subs != null) {
          for (int i = 0; i < subs.length(); i++) {
            JSONObject s = subs.getJSONObject(i);
            String u = s.optString("user");
            String fn = fn(s.optJSONObject("public"));
            if (fn != null) Prefs.setNombre(c, u, fn);
          }
        }
      } else if (m.has("data")) {
        JSONObject d = m.getJSONObject("data");
        if (d.optInt("seq") == seq) { msg = d; if (subOk) break; }
      }
    }
    if (!subOk && msg == null) return null;

    // Dos chulitos: el mensaje ya está en el teléfono.
    enviar(new JSONObject().put("note", new JSONObject().put("topic", topic).put("what", "recv").put("seq", seq)));

    if (msg != null) {
      String quien = msg.optString("from", from);
      if (grupo) r.nombre = Prefs.nombre(c, quien);
      Object cont = msg.opt("content");
      r.texto = texto(c, ses, topic, cont, yo, seq);
    }
    if (r.nombre != null) Prefs.setNombre(c, grupo ? from : topic, r.nombre);
    if (r.grupo != null) Prefs.setNombre(c, topic, r.grupo);
    try {
      enviar(new JSONObject().put("leave", new JSONObject().put("id", "5").put("topic", topic)));
      Thread.sleep(150);
    } catch (Exception ignored) { }
    return r;
  }

  // ---------- texto del mensaje (y descifrado) ----------

  private String texto(Context c, JSONObject ses, String topic, Object cont, String yo, int seq) {
    try {
      if (cont instanceof JSONObject) {
        JSONObject e2e = ((JSONObject) cont).optJSONObject("e2e");
        if (e2e != null) {
          String claro = descifrar(c, ses, topic, e2e, yo, seq);
          if (claro == null) return null;
          Object o = new org.json.JSONTokener(claro).nextValue();
          return legible(o);
        }
      }
      return legible(cont);
    } catch (Exception e) {
      return null;
    }
  }

  static String legible(Object o) {
    if (o == null) return null;
    if (o instanceof String) return ((String) o).trim();
    if (o instanceof JSONObject) {
      JSONObject j = (JSONObject) o;
      String t = j.optString("txt", "").trim();
      JSONArray ent = j.optJSONArray("ent");
      String tipo = null;
      if (ent != null && ent.length() > 0) {
        JSONObject e0 = ent.optJSONObject(0);
        String tp = e0 == null ? "" : e0.optString("tp");
        if ("IM".equals(tp)) {
          JSONObject dd = e0.optJSONObject("data");
          boolean stk = dd != null && (dd.optInt("stk", 0) == 1 || "sticker.webp".equals(dd.optString("name")));
          if (stk) return "🌟 Sticker";
          tipo = "📷 Foto";
        }
        else if ("AU".equals(tp)) tipo = "🎤 Nota de voz";
        else if ("VD".equals(tp)) tipo = "🎥 Video";
        else if ("EX".equals(tp)) tipo = "📎 Archivo";
      }
      if (!t.isEmpty()) return tipo != null ? tipo + " · " + t : t;
      return tipo;
    }
    return null;
  }

  private String descifrar(Context c, JSONObject ses, String topic, JSONObject e2e, String yo, int seq) throws Exception {
    JSONObject k = ses.optJSONObject("k");
    if (k == null) return null;
    int v = e2e.optInt("v");
    byte[] clave;
    if (v == 1) {
      JSONObject a = e2e.getJSONObject("a"), b = e2e.getJSONObject("b");
      JSONObject otro = a.optString("x").equals(k.optString("x")) ? b : a;
      clave = ecdh(k, otro);
    } else if (v == 2) {
      clave = claveGrupo(k, topic, e2e.optString("g"), yo, seq);
      if (clave == null) return null;
    } else {
      return null;
    }
    return aes(clave, e2e.getString("iv"), e2e.getString("ct"));
  }

  /** Busca en los mensajes anteriores del grupo la clave del grupo cifrada para mí. */
  private byte[] claveGrupo(JSONObject k, String topic, String id, String yo, int seq) throws Exception {
    enviar(new JSONObject().put("get", new JSONObject().put("id", "4").put("topic", topic).put("what", "data")
        .put("data", new JSONObject().put("before", seq).put("limit", 200))));
    JSONObject mejor = null;
    int mejorSeq = -1;
    while (true) {
      JSONObject m = siguiente();
      if (m == null) break;
      if (m.has("ctrl") && "4".equals(m.getJSONObject("ctrl").optString("id"))) break;
      if (!m.has("data")) continue;
      JSONObject d = m.getJSONObject("data");
      JSONObject ct = d.optJSONObject("content");
      if (ct == null || !"gk".equals(ct.optString("vk")) || !id.equals(ct.optString("id"))) continue;
      JSONObject w = ct.optJSONObject("w");
      if (w == null || !w.has(yo)) continue;
      if (d.optInt("seq") > mejorSeq) { mejorSeq = d.optInt("seq"); mejor = ct; }
    }
    if (mejor == null) return null;
    byte[] ecdh = ecdh(k, mejor.getJSONObject("a"));
    JSONObject env = mejor.getJSONObject("w").getJSONObject(yo);
    String raw = aes(ecdh, env.getString("iv"), env.getString("ct"));
    return Base64.decode(raw, Base64.DEFAULT);
  }

  private static byte[] ecdh(JSONObject mio, JSONObject otro) throws Exception {
    AlgorithmParameters ap = AlgorithmParameters.getInstance("EC");
    ap.init(new ECGenParameterSpec("secp256r1"));
    ECParameterSpec spec = ap.getParameterSpec(ECParameterSpec.class);
    KeyFactory kf = KeyFactory.getInstance("EC");
    PrivateKey priv = kf.generatePrivate(new ECPrivateKeySpec(num(mio.getString("d")), spec));
    PublicKey pub = kf.generatePublic(new ECPublicKeySpec(
        new ECPoint(num(otro.getString("x")), num(otro.getString("y"))), spec));
    KeyAgreement ka = KeyAgreement.getInstance("ECDH");
    ka.init(priv);
    ka.doPhase(pub, true);
    byte[] s = ka.generateSecret();
    if (s.length > 32) {
      byte[] r = new byte[32];
      System.arraycopy(s, s.length - 32, r, 0, 32);
      return r;
    }
    if (s.length < 32) {
      byte[] r = new byte[32];
      System.arraycopy(s, 0, r, 32 - s.length, s.length);
      return r;
    }
    return s;
  }

  private static BigInteger num(String b64url) {
    return new BigInteger(1, Base64.decode(b64url, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING));
  }

  private static String aes(byte[] clave, String iv, String ct) throws Exception {
    Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
    ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(clave, "AES"),
        new GCMParameterSpec(128, Base64.decode(iv, Base64.DEFAULT)));
    return new String(ci.doFinal(Base64.decode(ct, Base64.DEFAULT)), "UTF-8");
  }

  // ---------- utilidades ----------

  private static String fn(JSONObject pub) {
    if (pub == null) return null;
    String f = pub.optString("fn", "").trim();
    return f.isEmpty() ? null : f;
  }

  private void enviar(JSONObject o) {
    ws.send(o.toString());
  }

  private JSONObject siguiente() throws InterruptedException {
    long falta = limite - System.currentTimeMillis();
    if (falta <= 0) return null;
    JSONObject m = cola.poll(falta, TimeUnit.MILLISECONDS);
    return (m == null || m == FIN) ? null : m;
  }

  private JSONObject ctrl(String id) throws Exception {
    while (true) {
      JSONObject m = siguiente();
      if (m == null) return null;
      JSONObject k = m.optJSONObject("ctrl");
      if (k != null && id.equals(k.optString("id"))) return k;
    }
  }
}
