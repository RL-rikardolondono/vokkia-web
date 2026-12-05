package com.skynetgenesis.vokkia;

import android.Manifest;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.google.firebase.messaging.FirebaseMessaging;

public class LauncherActivity
        extends com.google.androidbrowserhelper.trusted.LauncherActivity {

    private static final int REQ_AVISOS = 77;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean lanzada = false;
    private boolean permisoListo = false;
    private boolean tokenListo = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.O) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
        if (isFinishing()) return;
        // Al abrir Vokkia se dan por vistos los avisos de mensajes.
        Prefs.borrarHistoriales(this);
        try {
            android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
            for (android.service.notification.StatusBarNotification sb : nm.getActiveNotifications()) {
                if (sb.getId() == 1 && sb.getTag() != null) nm.cancel(sb.getTag(), 1);
            }
        } catch (Exception ignored) { }

        // 1) Permiso de avisos (Android 13+): sin él el teléfono no puede timbrar.
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                   != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_AVISOS);
        } else {
            permisoListo = true;
        }

        // 2) Registro en Google para recibir llamadas, desde la primera vez.
        if (Prefs.token(this) != null) {
            tokenListo = true;
        } else {
            try {
                FirebaseMessaging.getInstance().getToken()
                    .addOnCompleteListener(t -> {
                        if (t.isSuccessful()) Prefs.setToken(this, t.getResult());
                        tokenListo = true;
                        intentarLanzar();
                    });
            } catch (Exception e) {
                tokenListo = true;
            }
        }
        // Nunca dejar la app esperando: a los 8 s se abre de todos modos.
        h.postDelayed(() -> { permisoListo = true; tokenListo = true; intentarLanzar(); }, 8000);
        intentarLanzar();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_AVISOS) {
            permisoListo = true;
            intentarLanzar();
        }
    }

    private void intentarLanzar() {
        if (lanzada || !permisoListo || !tokenListo || isFinishing()) return;
        lanzada = true;
        h.removeCallbacksAndMessages(null);
        launchTwa();
    }

    @Override
    protected boolean shouldLaunchImmediately() {
        return false;
    }

    @Override
    protected Uri getLaunchingUrl() {
        Uri uri = super.getLaunchingUrl();
        String tok = Prefs.token(this);
        if (tok != null && uri != null && uri.getQueryParameter("ntok") == null) {
            uri = uri.buildUpon().appendQueryParameter("ntok", tok).build();
        }
        if (uri != null && uri.getQueryParameter("nv") == null) {
            // Le dice a la web qué versión de la app tiene (desde la 1.4 puede recibir la sesión).
            uri = uri.buildUpon().appendQueryParameter("nv", "6").build();
        }
        return uri;
    }
}
