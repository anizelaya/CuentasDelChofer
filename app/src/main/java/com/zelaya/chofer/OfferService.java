package com.zelaya.chofer;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Lee la pantalla de la app de Uber para conductores cuando entra una oferta
 * y muestra un cartel arriba con "Conviene / Justo / No conviene".
 * Nunca toca la app de Uber: no acepta ni rechaza nada.
 */
public class OfferService extends AccessibilityService {

    private final Handler h = new Handler(Looper.getMainLooper());
    private Store st;
    private View overlay;
    private ToneGenerator tone;
    private boolean pending = false;
    private String lastSig = "";
    private long lastSigTs = 0;

    private final Runnable hide = this::removeOverlay;
    private final Runnable scan = this::scanNow;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        st = new Store(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        if (!e.getPackageName().toString().contains("ubercab")) return;
        if (e.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            StringBuilder nb = new StringBuilder();
            for (CharSequence c : e.getText()) if (c != null) nb.append(c).append(" | ");
            if (nb.length() > 0) handleText(nb.toString());
            return;
        }
        if (!pending) {
            pending = true;
            h.postDelayed(scan, 350);
        }
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        removeOverlay();
        if (tone != null) {
            tone.release();
            tone = null;
        }
        super.onDestroy();
    }

    private void scanNow() {
        pending = false;
        if (st == null) st = new Store(this);
        StringBuilder sb = new StringBuilder();
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            for (AccessibilityWindowInfo w : ws) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r == null) continue;
                CharSequence pk = r.getPackageName();
                if (pk != null && pk.toString().contains("ubercab")) collect(r, sb, 0);
            }
        } catch (Exception ignored) { }
        if (sb.length() == 0) {
            try {
                AccessibilityNodeInfo r = getRootInActiveWindow();
                if (r != null && r.getPackageName() != null && r.getPackageName().toString().contains("ubercab")) {
                    collect(r, sb, 0);
                }
            } catch (Exception ignored) { }
        }
        String text = sb.toString();
        st.seen(System.currentTimeMillis(), text.length());
        handleText(text);
    }

    private void handleText(String text) {
        if (st == null) st = new Store(this);
        if (text == null || text.isEmpty()) return;
        st.setRaw(text);

        OfferParser.Offer o = OfferParser.parse(text);
        if (o == null) return;

        String sig = Math.round(o.price) + "|" + Math.round(o.km * 10);
        long now = System.currentTimeMillis();
        if (sig.equals(lastSig) && now - lastSigTs < 90000) return;
        lastSig = sig;
        lastSigTs = now;

        int v = st.verdict(o.price, o.km);
        long ts = st.addOffer(o, v);
        feedback(v);
        showOverlay(o, v, ts);
    }

    private void collect(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 40 || sb.length() > 8000) return;
        CharSequence t = n.getText(), d = n.getContentDescription();
        if (t != null && t.length() > 0) sb.append(t).append(" | ");
        else if (d != null && d.length() > 0) sb.append(d).append(" | ");
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), sb, depth + 1);
    }

    private void feedback(int v) {
        if (st.b("vib", true)) {
            try {
                Vibrator vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                long[] pat = v == 2 ? new long[]{0, 350}
                        : v == 1 ? new long[]{0, 120, 120, 120}
                        : new long[]{0, 90, 90, 90, 90, 90};
                if (vb != null && vb.hasVibrator()) vb.vibrate(VibrationEffect.createWaveform(pat, -1));
            } catch (Exception ignored) { }
        }
        if (st.b("snd", true)) {
            try {
                if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
                int type = v == 2 ? ToneGenerator.TONE_PROP_ACK
                        : v == 1 ? ToneGenerator.TONE_PROP_BEEP
                        : ToneGenerator.TONE_PROP_NACK;
                tone.startTone(type, 300);
            } catch (Exception ignored) { }
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView tv(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(0xFFFFFFFF);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void showOverlay(OfferParser.Offer o, int v, long ts) {
        removeOverlay();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;

        int bg = v == 2 ? 0xEE0C7440 : v == 1 ? 0xEE8F5C00 : 0xEEB8231A;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(16));
        box.setBackground(d);

        double pk = o.price / o.km, neto = o.price - o.km * st.costKm(), mn = st.minFor(o.km);
        String verdict = v == 2 ? "CONVIENE" : v == 1 ? "JUSTO" : "NO CONVIENE";
        box.addView(tv(verdict + "  ·  viaje " + (st.largo(o.km) ? "largo" : "corto"), 20, true));
        box.addView(tv(Store.money(pk) + "/km  ·  te quedan " + Store.money(neto)
                + (o.min > 0 ? "  ·  " + Store.money(neto / (o.min / 60.0)) + "/h" : ""), 16, false));
        box.addView(tv(Store.money(o.price) + " · " + Store.one(o.km) + " km"
                + (o.min > 0 ? " · " + o.min + " min" : "")
                + "  ·  tu mínimo " + Store.money(mn) + "/km", 13, false));

        LinearLayout btns = new LinearLayout(this);
        Button take = new Button(this);
        take.setText("Lo tomé");
        take.setAllCaps(false);
        take.setOnClickListener(x -> {
            st.markTaken(ts);
            removeOverlay();
            Toast.makeText(this, "Viaje guardado", Toast.LENGTH_SHORT).show();
        });
        Button close = new Button(this);
        close.setText("Cerrar");
        close.setAllCaps(false);
        close.setOnClickListener(x -> removeOverlay());
        btns.addView(take, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(close, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(btns);

        LinearLayout outer = new LinearLayout(this);
        outer.setPadding(dp(10), 0, dp(10), 0);
        outer.addView(box, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.y = dp(70);
        try {
            wm.addView(outer, lp);
            overlay = outer;
            h.removeCallbacks(hide);
            h.postDelayed(hide, 15000);
        } catch (Exception e) {
            overlay = null;
        }
    }

    private void removeOverlay() {
        h.removeCallbacks(hide);
        if (overlay != null) {
            try {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm != null) wm.removeView(overlay);
            } catch (Exception ignored) { }
            overlay = null;
        }
    }
}
