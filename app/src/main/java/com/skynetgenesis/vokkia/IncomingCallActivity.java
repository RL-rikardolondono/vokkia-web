package com.skynetgenesis.vokkia;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

public class IncomingCallActivity extends Activity {
  static final String ACCION_CONTESTAR = "com.skynetgenesis.vokkia.CONTESTAR";
  static final String ACCION_CERRAR = "com.skynetgenesis.vokkia.CERRAR_LLAMADA";

  private final Handler h = new Handler(Looper.getMainLooper());
  private final BroadcastReceiver cerrar = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) { finish(); }
  };
  private String topic;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    topic = getIntent().getStringExtra("topic");
    if (ACCION_CONTESTAR.equals(getIntent().getAction())) { contestar(); return; }

    if (Build.VERSION.SDK_INT >= 27) {
      setShowWhenLocked(true);
      setTurnScreenOn(true);
    } else {
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
          | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    }
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    setContentView(R.layout.activity_incoming_call);
    boolean voz = getIntent().getBooleanExtra("voz", true);
    ((TextView) findViewById(R.id.vk_titulo)).setText((getIntent().getStringExtra("quien") != null ? getIntent().getStringExtra("quien") + "\n" : "")
        + (voz ? "Llamada entrante" : "Videollamada entrante"));
    findViewById(R.id.vk_contestar).setOnClickListener(v -> contestar());
    findViewById(R.id.vk_rechazar).setOnClickListener(v -> {
      VkMessagingService.terminarLlamada(this);
      finish();
    });
    IntentFilter f = new IntentFilter(ACCION_CERRAR);
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(cerrar, f, Context.RECEIVER_NOT_EXPORTED);
    else registerReceiver(cerrar, f);
    h.postDelayed(this::finish, 45000);
  }

  private void contestar() {
    VkMessagingService.terminarLlamada(this);
    if (Build.VERSION.SDK_INT >= 26) {
      KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
      if (km != null && km.isKeyguardLocked()) km.requestDismissKeyguard(this, null);
    }
    String q = topic == null ? null : "?contestar=" + android.net.Uri.encode(topic);
    startActivity(VkMessagingService.abrirApp(this, q));
    finish();
  }

  @Override
  protected void onDestroy() {
    h.removeCallbacksAndMessages(null);
    try { unregisterReceiver(cerrar); } catch (Exception ignored) { }
    super.onDestroy();
  }
}
