package com.skynetgenesis.vokkia;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CallActionReceiver extends BroadcastReceiver {
  static final String ACCION_RECHAZAR = "com.skynetgenesis.vokkia.RECHAZAR";

  @Override
  public void onReceive(Context c, Intent i) {
    VkMessagingService.terminarLlamada(c);
  }
}
