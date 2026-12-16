package com.ferhugar.mifotografia.cameratest;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String XIAOMI = "com.android.camera";
    private static final int LIGHT = 0xfff0f3f5, MUTED = 0xffaeb7c2, GOLD = 0xffdfc28b;
    private static final int BACK = 0xff101216, PANEL = 0xff1d232b, LINE = 0xff596574;
    private TextView status;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(root);
        setContentView(scroll);

        addText(root, "MI FOTOGRAFÍA", 15, GOLD, true, 6);
        addText(root, "Premium Edition", 31, LIGHT, true, 4);
        addText(root, "Titanium · Prueba Android 1.0", 14, MUTED, false, 24);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(22), dp(20), dp(20));
        card.setBackground(surface(PANEL, LINE, 18));
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));
        addText(card, "Cámara original Leica", 22, LIGHT, true, 10);
        addText(card, "Prueba el acceso directo a la cámara de tu Xiaomi. No se modificará ningún ajuste de la cámara.", 16, MUTED, false, 20);

        addButton(card, "Abrir cámara Xiaomi", true, v -> openXiaomi());
        addButton(card, "Abrir cámara del sistema", false, v -> openSystem());
        addText(card, "Resultado de la prueba", 13, GOLD, true, 8);
        status = addText(card, "Pulsa uno de los botones.", 15, LIGHT, false, 0);
        if (saved != null) status.setText(saved.getString("status", "Pulsa uno de los botones."));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        addText(root, "Prueba independiente. No accede a tus fotografías, ni sustituye tu aplicación web.", 14, MUTED, false, 0).setPadding(0, dp(24), 0, 0);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("status", status.getText().toString());
    }

    private void openXiaomi() {
        Intent launcher = getPackageManager().getLaunchIntentForPackage(XIAOMI);
        if (launcher != null && launch(launcher, "Acceso directo de Xiaomi")) return;
        Intent still = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).setPackage(XIAOMI);
        if (launch(still, "Modo foto de Xiaomi")) return;
        status.setText("Android no permite abrir la cámara Xiaomi con estos accesos. Prueba el botón de cámara del sistema.");
    }

    private void openSystem() {
        if (!launch(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Cámara del sistema")) {
            status.setText("El sistema no ofrece una cámara accesible mediante este botón.");
        }
    }

    private boolean launch(Intent intent, String name) {
        try {
            startActivity(intent);
            status.setText(name + ": Android aceptó la solicitud. Confirma si se abrió la cámara original y puedes usar Leica.");
            return true;
        } catch (ActivityNotFoundException | SecurityException ex) {
            return false;
        }
    }
    private int dp(float d) { return Math.round(d * getResources().getDisplayMetrics().density); }
    private GradientDrawable surface(int fill, int stroke, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill); bg.setCornerRadius(dp(radius)); bg.setStroke(dp(1), stroke);
        return bg;
    }
    private TextView addText(LinearLayout parent, String s, int sp, int color, boolean bold, int bottom) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setLineSpacing(dp(2), 1f);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(bottom); parent.addView(t, lp); return t;
    }
    private void addButton(LinearLayout parent, String label, boolean primary, View.OnClickListener click) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(16);
        b.setGravity(Gravity.CENTER); b.setTextColor(primary ? BACK : LIGHT);
        b.setBackground(surface(primary ? GOLD : 0xff29323c, primary ? GOLD : LINE, 12));
        b.setPadding(dp(10), dp(12), dp(10), dp(12)); b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14); parent.addView(b, lp);
    }
}
