package com.skynetgenesis.vokkia;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

final class Prefs {
  private Prefs() {}
  private static SharedPreferences sp(Context c) {
    return c.getSharedPreferences("vk", Context.MODE_PRIVATE);
  }
  static void setToken(Context c, String t) {
    if (t == null) return;
    sp(c).edit().putString("ntok", t).apply();
  }
  static String token(Context c) {
    return sp(c).getString("ntok", null);
  }

  /** Sesión que la web le entrega a la app: {t: token, e: vence(ms), u: uid, k: {d,x,y}} */
  static void setSesion(Context c, JSONObject o) {
    sp(c).edit().putString("ses", o.toString()).apply();
  }
  static JSONObject sesion(Context c) {
    try {
      String s = sp(c).getString("ses", null);
      return s == null ? null : new JSONObject(s);
    } catch (Exception e) { return null; }
  }
  static void borrarSesion(Context c) {
    sp(c).edit().remove("ses").apply();
  }

  static void setNombre(Context c, String id, String n) {
    if (id == null || n == null || n.isEmpty()) return;
    sp(c).edit().putString("n_" + id, n).apply();
  }
  static String nombre(Context c, String id) {
    return id == null ? null : sp(c).getString("n_" + id, null);
  }

  /** Últimos mensajes avisados de un chat (para mostrarlos juntos en el aviso). */
  static JSONArray historial(Context c, String topic) {
    try { return new JSONArray(sp(c).getString("h_" + topic, "[]")); }
    catch (Exception e) { return new JSONArray(); }
  }
  static void setHistorial(Context c, String topic, JSONArray a) {
    sp(c).edit().putString("h_" + topic, a.toString()).apply();
  }
  static void borrarHistoriales(Context c) {
    SharedPreferences.Editor ed = sp(c).edit();
    for (Map.Entry<String, ?> e : sp(c).getAll().entrySet()) {
      if (e.getKey().startsWith("h_")) ed.remove(e.getKey());
    }
    ed.apply();
  }
}
