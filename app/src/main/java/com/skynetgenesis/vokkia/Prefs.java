package com.skynetgenesis.vokkia;

import android.content.Context;

final class Prefs {
  private Prefs() {}
  static void setToken(Context c, String t) {
    if (t == null) return;
    c.getSharedPreferences("vk", Context.MODE_PRIVATE).edit().putString("ntok", t).apply();
  }
  static String token(Context c) {
    return c.getSharedPreferences("vk", Context.MODE_PRIVATE).getString("ntok", null);
  }
}
