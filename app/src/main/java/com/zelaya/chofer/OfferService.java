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

import org.json.JSONObject;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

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
        h.postDelayed(poll, 2000);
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
        // Texto que viene en el propio evento y en el elemento que cambió (las tarjetas de oferta a veces solo llegan así).
        try {
            StringBuilder eb = new StringBuilder();
            for (CharSequence c : e.getText()) if (c != null && c.length() > 0) eb.append(c).append(" | ");
            if (e.getContentDescription() != null) eb.append(e.getContentDescription()).append(" | ");
            AccessibilityNodeInfo src = e.getSource();
            if (src != null) collect(src, eb, 0);
            if (eb.length() > 0) {
                long now = System.currentTimeMillis();
                if (now - recentTs > 2500) recent.setLength(0);
                recentTs = now;
                if (recent.length() < 6000) recent.append(eb);
            }
        } catch (Exception ignored) { }
        if (!pending) {
            pending = true;
            h.postDelayed(scan, 350);
        }
        h.removeCallbacks(ocrSoon);
        h.postDelayed(ocrSoon, 700);
    }

    // ---------- Lectura por pantalla (cuando Uber no deja leer el texto) ----------

    private TextRecognizer ocr;
    private boolean ocrBusy = false;
    private long ocrTs = 0;
    private final Runnable ocrSoon = this::ocrNow;
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (CaptureService.running() && uberOnScreen()) ocrNow();
            h.postDelayed(this, 2000);
        }
    };

    private boolean uberOnScreen() {
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && r.getPackageName() != null && r.getPackageName().toString().contains("ubercab")) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private void ocrNow() {
        CaptureService cs = CaptureService.instance;
        long now = System.currentTimeMillis();
        if (cs == null || ocrBusy || overlay != null || now - ocrTs < 1200) return;
        android.graphics.Bitmap b = cs.grab();
        if (b == null) return;
        ocrBusy = true;
        ocrTs = now;
        try {
            if (ocr == null) ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            ocr.process(InputImage.fromBitmap(b, 0))
                    .addOnSuccessListener(t -> {
                        StringBuilder sb = new StringBuilder();
                        for (Text.TextBlock bl : t.getTextBlocks())
                            for (Text.Line l : bl.getLines()) sb.append(l.getText()).append(" | ");
                        String s = sb.toString();
                        if (s.contains("km") && (s.contains("ARS") || s.contains("$"))) handleText("[pantalla] " + s);
                    })
                    .addOnCompleteListener(x -> ocrBusy = false);
        } catch (Exception e) {
            ocrBusy = false;
        }
    }

    private String lastDiagKey = "";
    private final StringBuilder recent = new StringBuilder();
    private long recentTs = 0;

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
        StringBuilder diag = new StringBuilder();
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            for (AccessibilityWindowInfo w : ws) {
                AccessibilityNodeInfo r = w.getRoot();
                CharSequence pk = r == null ? null : r.getPackageName();
                int before = sb.length();
                if (r != null && pk != null && pk.toString().toLowerCase().contains("uber")) collect(r, sb, 0);
                diag.append("tipo ").append(w.getType()).append(" · ").append(w.getTitle()).append(" · ")
                        .append(pk).append(" · ").append(sb.length() - before).append(" letras\n");
            }
        } catch (Exception ex) { diag.append("error ventanas: ").append(ex.getMessage()); }
        if (recent.length() > 0 && System.currentTimeMillis() - recentTs < 2500) {
            diag.append("eventos: ").append(recent.length()).append(" letras\n");
            sb.append(" || ").append(recent);
        }
        st.setDiag(diag.toString());
        // Historial: cada vez que cambian las ventanas, se guarda una foto (así se ve qué había cuando entró la oferta).
        String key = diag.toString().replaceAll("\\d+ letras", "");
        if (!key.equals(lastDiagKey) || sb.indexOf("km") >= 0) {
            lastDiagKey = key;
            String t = sb.toString();
            st.addDiagLog(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())
                    + "\n" + diag + "texto: " + (t.length() > 600 ? t.substring(0, 600) + "…" : t));
        }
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

        if (OfferParser.isTripEnd(text) && !OfferParser.isNotOffer(text)) {
            JSONObject before = st.activePromo(System.currentTimeMillis());
            int nb = before == null ? -1 : st.promoCount(before);
            if (st.addFin(System.currentTimeMillis()) && before != null) {
                int na = st.promoCount(before);
                if (na > nb) {
                    String f = Store.faltan(na, Store.levels(before));
                    toast("Viaje contado · promo " + before.optString("nom") + ": " + na
                            + (f == null ? " · ¡todos los niveles!" : " · " + f));
                }
            }
        }

        OfferParser.Offer o = OfferParser.parse(text);
        if (o == null) {
            if (text.matches("(?is).*\\d\\s*km.*") && text.matches("(?is).*(\\$|ARS).*")) st.setMiss(text);
            return;
        }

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
        if (n == null || depth > 90 || sb.length() > 20000) return;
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

    private void toast(String s) {
        h.post(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show());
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

        JSONObject pr = st.activePromo(System.currentTimeMillis());
        if (pr != null) {
            int n = st.promoCount(pr);
            String f = Store.faltan(n, Store.levels(pr));
            boolean cerca = f != null && f.startsWith("faltan ") && Integer.parseInt(f.substring(7, f.indexOf(' ', 7))) <= 2;
            TextView pt = tv("Promo " + pr.optString("nom") + ": " + n + " viajes"
                    + (f == null ? " · ¡completa!" : " · " + f) + (cerca ? "  ¡Estás cerca!" : ""), 14, cerca);
            pt.setTextColor(0xFFFFD6EC);
            box.addView(pt);
        }

        LinearLayout btns = new LinearLayout(this);
        Button take = new Button(this);
        take.setText("Lo tomé");
        take.setAllCaps(false);
        take.setOnClickListener(x -> {
            st.markTaken(ts);
            removeOverlay();
            JSONObject p2 = st.activePromo(System.currentTimeMillis());
            if (p2 == null) toast("Viaje guardado");
            else {
                int n2 = st.promoCount(p2);
                String f2 = Store.faltan(n2, Store.levels(p2));
                toast("Viaje guardado · promo " + p2.optString("nom") + ": " + n2 + (f2 == null ? " · ¡completa!" : " · " + f2));
            }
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
