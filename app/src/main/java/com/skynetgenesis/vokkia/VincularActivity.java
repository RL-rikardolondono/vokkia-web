package com.skynetgenesis.vokkia;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;

import org.json.JSONObject;

/** Recibe de la web (una sola vez) la sesión, para que los avisos digan quién escribe y qué. */
public class VincularActivity extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    try {
      Uri u = getIntent().getData();
      String d = u == null ? null : u.getQueryParameter("d");
      if (d != null) {
        String js = new String(Base64.decode(d, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING), "UTF-8");
        JSONObject o = new JSONObject(js);
        if (o.optString("t").length() > 10 && o.optString("u").startsWith("usr")) Prefs.setSesion(this, o);
      }
    } catch (Exception ignored) { }
    finish();
    overridePendingTransition(0, 0);
  }
}
