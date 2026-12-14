package com.zelaya.chofer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    static final int BG = 0xFFFFFFFF, INK = 0xFF2B1A25, MUTE = 0xFF8C8590, MINT = 0xFFDB127A,
            CARD = 0xFFF2EEF1, PINK = 0xFFFDE7F2, OK = 0xFF1C9A57, WARN = 0xFFC7860A, BAD = 0xFFD8343D;
    static final String[] TABS = {"Hoy", "Promos", "Ofertas", "Nafta", "Gastos", "Ajustes"};
    static final String[] CATS = {"Lavado", "Service / aceite", "Cubiertas", "Monotributo", "Ingresos Brutos",
            "Seguro", "Peaje / estacionamiento", "Celular / datos", "Comida en la calle", "Otro"};

    Store st;
    LinearLayout content, bar;
    int tab = 0;
    boolean semana = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = new Store(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        try {
            getWindow().setStatusBarColor(MINT);
            getWindow().setNavigationBarColor(0xFFF7F4F6);
        } catch (Exception ignored) { }

        TextView head = text("MetaDriver", 22, 0xFFFFFFFF, true);
        head.setBackgroundColor(MINT);
        head.setPadding(dp(18), dp(12), dp(18), dp(12));
        root.addView(head, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFFF7F4F6);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            Button t = new Button(this);
            t.setText(TABS[i]);
            t.setAllCaps(false);
            t.setTextSize(12);
            t.setPadding(0, 0, 0, 0);
            t.setBackgroundColor(0);
            t.setOnClickListener(v -> { tab = k; render(); });
            bar.addView(t, new LinearLayout.LayoutParams(0, dp(56), 1f));
        }
        root.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 77) return;
        if (res != RESULT_OK || data == null) {
            Toast.makeText(this, "No se encendió la lectura de pantalla", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(this, CaptureService.class).putExtra("code", res).putExtra("data", data);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        Toast.makeText(this, "Listo: abrí Uber", Toast.LENGTH_LONG).show();
        content.postDelayed(this::render, 800);
    }

    // ---------- ayudas de pantalla ----------

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    TextView text(String s, float sp, int c, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    void add(View v) { content.addView(v); }

    void h2(String s) {
        TextView t = text(s, 19, INK, true);
        t.setPadding(0, dp(22), 0, dp(6));
        add(t);
    }

    void note(String s) { add(text(s, 14, MUTE, false)); }

    EditText field(String hint, boolean numeric) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(INK);
        e.setHintTextColor(MUTE);
        e.setTextSize(16);
        e.setSingleLine(true);
        if (numeric) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    Button button(String s, View.OnClickListener l) { return button(s, l, true); }

    Button button(String s, View.OnClickListener l, boolean main) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(main ? 0xFFFFFFFF : INK);
        b.setBackground(round(main ? MINT : CARD, 22));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(PINK, 18));
        c.setPadding(dp(16), dp(12), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        c.setLayoutParams(lp);
        return c;
    }

    LinearLayout row(View... vs) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (View v : vs) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), dp(4), dp(3), dp(4));
            r.addView(v, lp);
        }
        return r;
    }

    LinearLayout withButton(TextView t, Button b) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(b, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return r;
    }

    LinearLayout item(String s, int c, String list, long ts) {
        return withButton(text(s, 15, c, false), button("Borrar", v -> confirmDelete(list, ts), false));
    }

    void confirmDelete(String list, long ts) {
        new AlertDialog.Builder(this)
                .setMessage("¿Borrar este registro?")
                .setPositiveButton("Borrar", (d, w) -> { st.remove(list, ts); render(); })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    static double val(EditText e) {
        try {
            return Double.parseDouble(e.getText().toString().trim().replace(',', '.'));
        } catch (Exception x) {
            return -1;
        }
    }

    static String hm(long ts) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ts)); }
    static String dm(long ts) { return new SimpleDateFormat("dd/MM", Locale.US).format(new Date(ts)); }
    int color(int v) { return v == 2 ? OK : v == 1 ? WARN : BAD; }

    boolean serviceOn() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    void render() {
        content.removeAllViews();
        for (int i = 0; i < bar.getChildCount(); i++) ((Button) bar.getChildAt(i)).setTextColor(i == tab ? MINT : MUTE);
        switch (tab) {
            case 0: hoy(); break;
            case 1: promos(); break;
            case 2: ofertas(); break;
            case 3: nafta(); break;
            case 4: gastos(); break;
            default: ajustes();
        }
    }

    // ---------- HOY ----------

    void hoy() {
        String today = Store.dayKey(System.currentTimeMillis());
        double cob = 0, km = 0, g = 0;
        List<JSONObject> hoy = new ArrayList<>();
        JSONArray tr = st.list("trips");
        for (int i = 0; i < tr.length(); i++) {
            JSONObject o = tr.optJSONObject(i);
            if (o == null || !Store.dayKey(o.optLong("ts")).equals(today)) continue;
            hoy.add(o);
            cob += o.optDouble("m", 0);
            km += o.optDouble("km", 0);
        }
        JSONArray ga = st.list("gastos");
        for (int i = 0; i < ga.length(); i++) {
            JSONObject o = ga.optJSONObject(i);
            if (o != null && Store.dayKey(o.optLong("ts")).equals(today)) g += o.optDouble("m", 0);
        }
        double cost = st.costKm(), neto = cob - km * cost - g;
        int n = hoy.size();

        note("Lo que te queda hoy");
        add(text(Store.money(neto), 44, MINT, true));
        note(n + (n == 1 ? " viaje" : " viajes") + " · cobraste " + Store.money(cob)
                + " · nafta y desgaste " + Store.money(km * cost) + (g > 0 ? " · gastos " + Store.money(g) : ""));
        double meta = st.meta();
        if (meta > 0) note(neto >= meta ? "Llegaste a la meta de " + Store.money(meta) + "."
                : "Te faltan " + Store.money(meta - neto) + " para la meta de " + Store.money(meta) + ".");

        st.seedPromos();
        JSONArray ps = st.list("promos");
        long nowT = System.currentTimeMillis();
        for (int i = 0; i < ps.length(); i++) {
            JSONObject pr = ps.optJSONObject(i);
            if (pr == null || !Store.dayOk(pr, nowT)) continue;
            int pn = st.promoCount(pr);
            String f = Store.faltan(pn, Store.levels(pr));
            boolean on = Store.inWindow(pr, nowT);
            TextView pt = text("Promo " + pr.optString("nom") + (on ? " (activa)" : "") + ": " + pn + " viajes · "
                    + (f == null ? "¡completa!" : f), 15, on ? MINT : INK, on);
            pt.setOnClickListener(v -> { tab = 1; render(); });
            add(pt);
        }

        if (serviceOn()) {
            add(text("Lector de ofertas activo.", 14, OK, false));
            if (CaptureService.running()) {
                add(text("Lectura de pantalla encendida: ya te puedo avisar en cada oferta.", 14, OK, true));
                add(button("Apagar lectura de pantalla", v -> {
                    startService(new Intent(this, CaptureService.class).setAction("stop"));
                    content.postDelayed(this::render, 500);
                }, false));
            } else {
                add(text("Falta encender la lectura de pantalla (Uber no deja leer el texto de las ofertas).", 15, WARN, true));
                add(button("Encender lectura de pantalla", v -> {
                    if (android.os.Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
                    android.media.projection.MediaProjectionManager m =
                            (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                    startActivityForResult(m.createScreenCaptureIntent(), 77);
                }));
                note("Android te va a preguntar si querés compartir o grabar la pantalla: elegí \"Pantalla completa\" y tocá Empezar. Hay que hacerlo cada vez que salís a manejar.");
            }
        } else {
            add(text("El lector de ofertas está apagado.", 16, WARN, true));
            add(button("Activar lector de ofertas", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
            note("En la lista buscá \"MetaDriver\" (a veces está dentro de \"Apps instaladas\" o \"Servicios descargados\") y activalo.");
        }

        h2("Cargar viaje a mano");
        EditText m = field("Ganancia $", true), k = field("Km totales", true);
        add(row(m, k));
        add(button("Guardar viaje", v -> {
            double mm = val(m);
            if (mm <= 0) return;
            st.addTrip(System.currentTimeMillis(), mm, Math.max(0, val(k)), 0, "manual");
            render();
        }));

        h2("Viajes de hoy");
        if (hoy.isEmpty()) note("Todavía no hay viajes. Tocá \"Lo tomé\" en el cartel de la oferta o cargalos a mano.");
        for (int i = hoy.size() - 1; i >= 0; i--) {
            JSONObject o = hoy.get(i);
            double mm = o.optDouble("m", 0), kk = o.optDouble("km", 0);
            String s = hm(o.optLong("ts")) + "   " + Store.money(mm)
                    + (kk > 0 ? "   " + Store.one(kk) + " km   " + Store.money(mm / kk) + "/km" : "");
            add(item(s, kk > 0 ? color(st.verdict(mm, kk)) : INK, "trips", o.optLong("ts")));
        }
        note("La jornada cierra a las 5 de la mañana: un viaje a la 1 cuenta para el día anterior.");
    }

    // ---------- PROMOS ----------

    static final String[] DOW = {"lun", "mar", "mié", "jue", "vie", "sáb", "dom"};

    static String hhmm(int min) { return String.format(Locale.US, "%02d:%02d", min / 60, min % 60); }

    static String ddmm(String iso) { return iso.length() >= 10 ? iso.substring(8, 10) + "/" + iso.substring(5, 7) : iso; }

    String diasTxt(String dias) {
        if (dias.equals("1111100")) return "lun a vie";
        if (dias.equals("1111000")) return "lun a jue";
        if (dias.equals("1111111")) return "todos los días";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7 && i < dias.length(); i++) if (dias.charAt(i) == '1') b.append(b.length() > 0 ? ", " : "").append(DOW[i]);
        return b.toString();
    }

    /** "Activa ahora", "Próxima: mar 06:00" o "Terminó". */
    String estado(JSONObject p, long now) {
        if (Store.inWindow(p, now)) return "ACTIVA AHORA";
        Calendar c = Calendar.getInstance();
        for (int k = 0; k < 15; k++) {
            c.setTimeInMillis(now);
            c.add(Calendar.DAY_OF_MONTH, k);
            c.set(Calendar.HOUR_OF_DAY, p.optInt("d") / 60);
            c.set(Calendar.MINUTE, p.optInt("d") % 60);
            long t = c.getTimeInMillis();
            if (t > now && Store.dayOk(p, t)) return "Próxima: " + DOW[Store.dow(t)] + " " + hhmm(p.optInt("d"));
        }
        return Store.date(now).compareTo(p.optString("fin")) > 0 ? "Terminó" : "Sin próximos horarios";
    }

    View barra(double f, boolean done) {
        LinearLayout b = new LinearLayout(this);
        b.setBackground(round(0xFFF3D3E4, 6));
        View fill = new View(this);
        fill.setBackground(round(done ? MINT : 0xFFF07BB4, 6));
        f = Math.max(0, Math.min(1, f));
        if (f > 0) b.addView(fill, new LinearLayout.LayoutParams(0, dp(10), (float) f));
        if (f < 1) b.addView(new View(this), new LinearLayout.LayoutParams(0, dp(10), (float) (1 - f)));
        return b;
    }

    void promos() {
        st.seedPromos();
        long now = System.currentTimeMillis();
        JSONArray ps = st.list("promos");
        h2("Mis promos");
        note("Cuentan solos los viajes que marcás con \"Lo tomé\" y los que el lector ve terminar. Si se escapa alguno, tocá +1.");
        if (ps.length() == 0) note("No tenés promos cargadas. Agregá una abajo.");
        for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.optJSONObject(i);
            if (p != null) promoCard(p, now);
        }

        h2("Agregar promo");
        note("Copiá los datos de la pantalla de la promo en Uber.");
        EditText nom = field("Nombre (ej: Tarde)", false);
        add(nom);
        final boolean[] dias = {true, true, true, true, true, false, false};
        LinearLayout dr = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            final int k = i;
            Button b = button(String.valueOf(Store.DIAS.charAt(i)), null, dias[i]);
            b.setPadding(0, 0, 0, 0);
            b.setOnClickListener(v -> {
                dias[k] = !dias[k];
                b.setBackground(round(dias[k] ? MINT : CARD, 22));
                b.setTextColor(dias[k] ? 0xFFFFFFFF : INK);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp.setMargins(dp(2), dp(4), dp(2), dp(4));
            dr.addView(b, lp);
        }
        add(dr);
        EditText desde = field("Desde (ej: 12)", false), hasta = field("Hasta (ej: 20)", false);
        add(row(desde, hasta));
        EditText ini = field("Empieza dd/mm", false), fin = field("Termina dd/mm", false);
        ini.setText(ddmm(Store.date(now)));
        add(row(ini, fin));
        EditText lv = field("Niveles: 21=21630, 30=9270", false);
        add(lv);
        note("En niveles poné viajes=plata de cada nivel, separados por coma.");
        add(button("Guardar promo", v -> {
            try {
                int d = parseHora(desde.getText().toString()), h = parseHora(hasta.getText().toString());
                String a = isoDate(ini.getText().toString()), b = isoDate(fin.getText().toString());
                if (b.compareTo(a) < 0) b = (Integer.parseInt(b.substring(0, 4)) + 1) + b.substring(4);
                List<int[]> L = new ArrayList<>();
                for (String part : lv.getText().toString().split("[,;]")) {
                    String[] kv = part.trim().split("[=:]");
                    if (kv.length < 2) continue;
                    L.add(new int[]{Integer.parseInt(kv[0].trim()), (int) OfferParser.num(kv[1].replace("$", "").trim())});
                }
                if (L.isEmpty() || h <= d) throw new Exception();
                StringBuilder ds = new StringBuilder();
                for (boolean x : dias) ds.append(x ? '1' : '0');
                String n = nom.getText().toString().trim();
                st.addPromo(n.isEmpty() ? "Promo" : n, ds.toString(), d, h, a, b, L.toArray(new int[0][]));
                Toast.makeText(this, "Promo guardada", Toast.LENGTH_SHORT).show();
                render();
            } catch (Exception e) {
                Toast.makeText(this, "Revisá los datos: horas, fechas dd/mm y niveles", Toast.LENGTH_LONG).show();
            }
        }));
    }

    static int parseHora(String s) {
        s = s.trim().toLowerCase(Locale.US).replace("h", "").replace(".", ":");
        String[] p = s.split(":");
        int h = Integer.parseInt(p[0].trim()), m = p.length > 1 && !p[1].trim().isEmpty() ? Integer.parseInt(p[1].trim()) : 0;
        if (h == 24) h = 24;
        return h * 60 + m;
    }

    static String isoDate(String s) {
        String[] p = s.trim().split("[/\\-.]");
        int d = Integer.parseInt(p[0].trim()), m = Integer.parseInt(p[1].trim());
        int y = Calendar.getInstance().get(Calendar.YEAR);
        if (p.length > 2) { y = Integer.parseInt(p[2].trim()); if (y < 100) y += 2000; }
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d);
    }

    void promoCard(JSONObject p, long now) {
        final long id = p.optLong("id");
        LinearLayout c = card();
        String est = estado(p, now);
        boolean on = est.startsWith("ACTIVA");
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(p.optString("nom"), 20, INK, true), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = text(est, 12, on ? 0xFFFFFFFF : MINT, true);
        chip.setBackground(round(on ? MINT : 0xFFFFFFFF, 14));
        chip.setPadding(dp(10), dp(4), dp(10), dp(4));
        top.addView(chip);
        c.addView(top);
        c.addView(text(diasTxt(p.optString("dias")) + " · " + hhmm(p.optInt("d")) + " a " + hhmm(p.optInt("h"))
                + " · hasta el " + ddmm(p.optString("fin")), 14, MUTE, false));

        int n = st.promoCount(p);
        int[][] lv = Store.levels(p);
        int total = 0, ganado = 0;
        for (int[] l : lv) { total += l[1]; if (n >= l[0]) ganado += l[1]; }
        TextView big = text(n + (n == 1 ? " viaje" : " viajes"), 34, MINT, true);
        big.setPadding(0, dp(8), 0, 0);
        c.addView(big);
        String f = Store.faltan(n, lv);
        c.addView(text(f == null ? "¡Completaste todos los niveles!" : "Te " + f, 17, INK, true));
        c.addView(text("Ganado: " + Store.money(ganado) + " de " + Store.money(total), 14, MUTE, false));

        int prev = 0;
        for (int i = 0; i < lv.length; i++) {
            boolean done = n >= lv[i][0];
            c.addView(text((done ? "✓ " : "") + "Nivel " + (i + 1) + " · " + lv[i][0] + " viajes · " + Store.money(lv[i][1]),
                    14, done ? MINT : INK, done));
            c.addView(barra((double) (n - prev) / Math.max(1, lv[i][0] - prev), done));
            prev = lv[i][0];
        }

        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, dp(10), 0, 0);
        Button plus = button("+1 viaje", v -> {
            int before = st.promoCount(p);
            st.adjustPromo(id, 1);
            for (int[] l : lv) if (before < l[0] && before + 1 >= l[0])
                Toast.makeText(this, "¡Nivel completado! +" + Store.money(l[1]), Toast.LENGTH_LONG).show();
            render();
        });
        Button minus = button("−1", v -> { st.adjustPromo(id, -1); render(); }, false);
        Button del = button("Borrar", v -> new AlertDialog.Builder(this)
                .setMessage("¿Borrar la promo " + p.optString("nom") + "?")
                .setPositiveButton("Borrar", (d, w) -> { st.removePromo(id); render(); })
                .setNegativeButton("Cancelar", null).show(), false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 2f);
        lp.setMargins(0, 0, dp(6), 0);
        btns.addView(plus, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(52), 1f);
        lp2.setMargins(dp(3), 0, dp(3), 0);
        btns.addView(minus, lp2);
        btns.addView(del, new LinearLayout.LayoutParams(0, dp(52), 1f));
        c.addView(btns);
        add(c);
    }

    // ---------- OFERTAS ----------

    void ofertas() {
        long now = System.currentTimeMillis();
        String today = Store.dayKey(now);
        add(row(button("Hoy", v -> { semana = false; render(); }, !semana),
                button("Últimos 7 días", v -> { semana = true; render(); }, semana)));

        List<JSONObject> L = new ArrayList<>();
        JSONArray of = st.list("offers");
        for (int i = 0; i < of.length(); i++) {
            JSONObject o = of.optJSONObject(i);
            if (o == null) continue;
            long ts = o.optLong("ts");
            if (semana ? ts > now - 7L * 86400000L : Store.dayKey(ts).equals(today)) L.add(o);
        }
        int n = L.size(), good = 0, taken = 0;
        double spk = 0, tpk = 0;
        for (JSONObject o : L) {
            double pk = o.optDouble("m", 0) / Math.max(o.optDouble("km", 1), 0.1);
            spk += pk;
            if (o.optInt("v") == 2) good++;
            if (o.optBoolean("taken")) { taken++; tpk += pk; }
        }
        double cob = 0;
        JSONArray tr = st.list("trips");
        for (int i = 0; i < tr.length(); i++) {
            JSONObject o = tr.optJSONObject(i);
            if (o == null) continue;
            long ts = o.optLong("ts");
            if (semana ? ts > now - 7L * 86400000L : Store.dayKey(ts).equals(today)) cob += o.optDouble("m", 0);
        }

        h2(semana ? "Últimos 7 días" : "Hoy");
        if (n == 0) {
            note("Todavía no se leyó ninguna oferta. Activá el lector y abrí Uber.");
        } else {
            add(text(n + " ofertas · " + Math.round(100.0 * good / n) + "% convenían · " + taken + " tomadas", 16, INK, true));
            note("Promedio de las ofertas: " + Store.money(spk / n) + "/km"
                    + (taken > 0 ? " · de las que tomaste: " + Store.money(tpk / taken) + "/km" : ""));
        }
        note("Cobraste en viajes: " + Store.money(cob));

        h2("Por hora");
        int[] c = new int[24], gd = new int[24];
        double[] pks = new double[24];
        for (JSONObject o : L) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(o.optLong("ts"));
            int hh = cal.get(Calendar.HOUR_OF_DAY);
            c[hh]++;
            if (o.optInt("v") == 2) gd[hh]++;
            pks[hh] += o.optDouble("m", 0) / Math.max(o.optDouble("km", 1), 0.1);
        }
        boolean any = false;
        for (int j = 0; j < 24; j++) {
            int hh = (j + 5) % 24;
            if (c[hh] == 0) continue;
            any = true;
            add(text(String.format(Locale.US, "%02d h", hh) + "  ·  " + c[hh] + " ofertas  ·  "
                    + Math.round(100.0 * gd[hh] / c[hh]) + "% convienen  ·  " + Store.money(pks[hh] / c[hh]) + "/km",
                    14, gd[hh] * 2 >= c[hh] ? OK : INK, false));
        }
        if (!any) note("Sin datos todavía.");

        h2("Últimas ofertas");
        int shown = 0;
        for (int i = L.size() - 1; i >= 0 && shown < 40; i--, shown++) {
            JSONObject o = L.get(i);
            final long ts = o.optLong("ts");
            double mm = o.optDouble("m", 0), kk = o.optDouble("km", 0);
            String s = hm(ts) + "  " + Store.money(mm) + "  " + Store.one(kk) + " km  "
                    + Store.money(mm / Math.max(kk, 0.1)) + "/km" + (o.optBoolean("taken") ? "  · tomada" : "");
            TextView t = text(s, 14, color(o.optInt("v")), false);
            t.setOnLongClickListener(x -> { confirmDelete("offers", ts); return true; });
            if (o.optBoolean("taken")) add(t);
            else add(withButton(t, button("Lo tomé", x -> { st.markTaken(ts); render(); })));
        }

        if (shown > 0) note("Si una oferta quedó mal leída, mantenela apretada para borrarla.");

        h2("Lo último que leyó de Uber");
        long seen = st.seenTs();
        add(text(seen == 0 ? "El lector todavía no vio la pantalla de Uber. Con Uber abierto, volvé a esta pestaña."
                : "El lector vio Uber por última vez el " + dm(seen) + " a las " + hm(seen)
                + (st.seenChars() == 0 ? ", pero no pudo leer ningún texto." : "."), 14, seen == 0 ? WARN : INK, false));
        final String raw = st.raw();
        note(raw.isEmpty() ? "Nada todavía." : (raw.length() > 700 ? raw.substring(0, 700) + "…" : raw));
        if (!raw.isEmpty()) {
            add(button("Copiar texto leído", v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("uber", raw));
                Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
            }));
        }
        note("Si una oferta no se detecta bien, copiá este texto y pasáselo a Claude para ajustar el lector.");

        final String diag = st.diag();
        if (!diag.isEmpty()) {
            h2("Ventanas que ve el lector");
            note(diag);
            final String all = "VENTANAS:\n" + diag + "\nTEXTO:\n" + raw + "\nNO ENTENDIDA:\n" + st.miss()
                    + "\nHISTORIAL:\n" + st.diagLog();
            add(button("Copiar diagnóstico completo", v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("uber", all));
                Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
            }));
        }

        final String miss = st.miss();
        if (!miss.isEmpty()) {
            h2("Última oferta que no pude entender");
            note(dm(st.missTs()) + " " + hm(st.missTs()) + " · " + (miss.length() > 700 ? miss.substring(0, 700) + "…" : miss));
            add(button("Copiar oferta no entendida", v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("uber", miss));
                Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
            }));
        }
    }

    // ---------- NAFTA ----------

    void nafta() {
        int N = (int) Math.max(1, Math.round(st.lineas()));
        double T = st.tanque(), lin = st.d("lin", -1);

        note("Tanque de " + Store.one(T) + " L · " + Store.one(T / N) + " L por línea");
        add(text(lin < 0 ? "Marcá tus líneas" : ((int) lin) + " de " + N + " líneas", 30, INK, true));

        LinearLayout gauge = new LinearLayout(this);
        for (int i = 0; i < N; i++) {
            View seg = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(dp(5));
            d.setColor(lin >= 0 && i < lin ? (lin <= Math.ceil(N / 4.0) ? BAD : MINT) : CARD);
            seg.setBackground(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(dp(2), dp(6), dp(2), dp(6));
            gauge.addView(seg, lp);
        }
        add(gauge);
        add(row(button("− una línea", v -> setLin(-1), false), button("+ una línea", v -> setLin(1))));
        if (lin >= 0) {
            double left = lin / N * T, fill = T - left;
            add(text("Te quedan " + Store.one(left) + " L · te alcanza para " + Math.round(left * st.kmL()) + " km", 15, INK, false));
            note("Para llenar: " + Store.one(fill) + " L ≈ " + Store.money(fill * st.precio()));
        }

        h2("Registrar carga");
        EditText eL = field("Litros (o m³ de GNC)", true), eT = field("Pagaste $", true),
                eA = field("Líneas antes", true), eD = field("Líneas después", true), eO = field("Odómetro (opcional)", true);
        add(row(eL, eT));
        add(row(eA, eD));
        add(eO);
        add(button("Guardar carga", v -> {
            double lt = val(eL), pago = val(eT);
            if (lt <= 0 || pago <= 0) return;
            st.addCarga(lt, pago, val(eA), val(eD), val(eO));
            render();
        }));

        JSONArray cs = st.list("cargas");
        double kmSum = 0, ltSum = 0;
        JSONObject prev = null;
        for (int i = 0; i < cs.length(); i++) {
            JSONObject c = cs.optJSONObject(i);
            if (c == null || c.optDouble("odo", -1) <= 0 || c.optDouble("la", -1) < 0) continue;
            if (prev != null) {
                double used = prev.optDouble("la") / N * T + prev.optDouble("l") - c.optDouble("la") / N * T;
                double dist = c.optDouble("odo") - prev.optDouble("odo");
                if (used > 1 && dist > 0 && dist < 3000) { kmSum += dist; ltSum += used; }
            }
            prev = c;
        }
        if (ltSum > 0) {
            final double real = kmSum / ltSum;
            add(text("Tu consumo real: " + Store.one(real) + " km/L (en " + Math.round(kmSum) + " km)", 15, OK, false));
            add(button("Usar este consumo", v -> { st.setD("kmL", Math.round(real * 10) / 10.0); render(); }));
        } else {
            note("Si anotás el odómetro y las líneas antes en cada carga, después de dos cargas calculo tu consumo real.");
        }

        h2("Cargas");
        if (cs.length() == 0) note("Sin cargas todavía.");
        for (int i = cs.length() - 1; i >= 0 && i >= cs.length() - 20; i--) {
            JSONObject c = cs.optJSONObject(i);
            if (c == null) continue;
            double lt = c.optDouble("l", 0), pago = c.optDouble("t", 0);
            add(item(dm(c.optLong("ts")) + "  " + Store.one(lt) + " L  " + Store.money(pago)
                    + (lt > 0 ? "  (" + Store.money(pago / lt) + "/L)" : ""), INK, "cargas", c.optLong("ts")));
        }
    }

    void setLin(int delta) {
        int N = (int) Math.max(1, Math.round(st.lineas()));
        double lin = st.d("lin", -1);
        if (lin < 0) lin = Math.round(N / 2.0);
        st.setD("lin", Math.max(0, Math.min(N, lin + delta)));
        render();
    }

    // ---------- GASTOS ----------

    void gastos() {
        h2("Otros gastos");
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CATS));
        add(sp);
        EditText m = field("Monto $", true), nt = field("Nota (opcional)", false);
        add(row(m, nt));
        add(button("Guardar gasto", v -> {
            double mm = val(m);
            if (mm <= 0) return;
            st.addGasto(String.valueOf(sp.getSelectedItem()), mm, nt.getText().toString().trim());
            render();
        }));

        String mes = Store.dayKey(System.currentTimeMillis()).substring(0, 7);
        h2("Gastos del mes");
        JSONArray ga = st.list("gastos");
        double tot = 0;
        int cnt = 0;
        for (int i = ga.length() - 1; i >= 0; i--) {
            JSONObject o = ga.optJSONObject(i);
            if (o == null || !Store.dayKey(o.optLong("ts")).startsWith(mes)) continue;
            tot += o.optDouble("m", 0);
            cnt++;
            String nota = o.optString("nota", "");
            add(item(dm(o.optLong("ts")) + "  " + o.optString("cat") + "  " + Store.money(o.optDouble("m", 0))
                    + (nota.isEmpty() ? "" : "  · " + nota), INK, "gastos", o.optLong("ts")));
        }
        if (cnt == 0) note("Sin gastos este mes.");
        else add(text("Total del mes: " + Store.money(tot), 16, INK, true));
    }

    // ---------- AJUSTES ----------

    void ajustes() {
        Map<String, String> F = new LinkedHashMap<>();
        F.put("minC", "Mínimo viajes cortos $/km");
        F.put("minL", "Mínimo viajes largos $/km");
        F.put("corte", "Largo desde (km)");
        F.put("meta", "Meta por día $");
        F.put("tanque", "Tanque (litros)");
        F.put("lineas", "Líneas del medidor lleno");
        F.put("kmL", "Km por litro");
        F.put("precio", "Precio del litro $");
        F.put("desgaste", "Desgaste por km $");

        h2("Tus números");
        note("Corto o largo se decide solo, según los km de la oferta (buscar al pasajero + viaje).");
        final Map<String, EditText> E = new LinkedHashMap<>();
        for (Map.Entry<String, String> f : F.entrySet()) {
            if (f.getKey().equals("tanque")) h2("Tu auto");
            EditText e = field("", true);
            e.setText(Store.plain(st.get(f.getKey())));
            E.put(f.getKey(), e);
            add(row(text(f.getValue(), 15, INK, false), e));
        }
        add(button("Guardar", v -> {
            for (Map.Entry<String, EditText> en : E.entrySet()) {
                double x = val(en.getValue());
                if (x >= 0) st.setD(en.getKey(), x);
            }
            Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show();
            render();
        }));
        double nafta = st.precio() / Math.max(st.kmL(), 1);
        add(text("Cada km te cuesta " + Store.money(st.costKm()) + " (nafta " + Store.money(nafta)
                + " + desgaste " + Store.money(st.get("desgaste")) + "). Mínimos: " + Store.money(st.minFor(0))
                + "/km en cortos y " + Store.money(st.minFor(1e9)) + "/km en largos.", 15, INK, false));
        note("Los valores del Onix Joy son aproximados: contá tus líneas con el tanque lleno. Desgaste = cubiertas, aceite, frenos y service repartidos por km. Si ponés 0 en un mínimo, se usa el doble de tu costo por km.");

        h2("Avisos");
        Switch s1 = new Switch(this);
        s1.setText("Sonido en cada oferta");
        s1.setTextColor(INK);
        s1.setPadding(0, dp(8), 0, dp(8));
        s1.setChecked(st.b("snd", true));
        s1.setOnCheckedChangeListener((btn, on) -> st.setB("snd", on));
        add(s1);
        Switch s2 = new Switch(this);
        s2.setText("Vibración en cada oferta");
        s2.setTextColor(INK);
        s2.setPadding(0, dp(8), 0, dp(8));
        s2.setChecked(st.b("vib", true));
        s2.setOnCheckedChangeListener((btn, on) -> st.setB("vib", on));
        add(s2);
        note("Conviene: un tono y una vibración larga. Justo: dos cortas. No conviene: tres cortas.");

        h2("Probar el lector");
        note("Pegá el texto de una oferta y fijate qué entiende.");
        EditText tx = new EditText(this);
        tx.setTextColor(INK);
        tx.setHintTextColor(MUTE);
        tx.setHint("Ej: UberX $ 4.500 · 5 min (1,8 km) · Viaje de 14 min (6,2 km)");
        tx.setMinLines(3);
        add(tx);
        TextView res = text("", 15, INK, false);
        add(button("Probar", v -> {
            OfferParser.Offer o = OfferParser.parse(tx.getText().toString());
            if (o == null) {
                res.setText("No encontré una oferta: necesito un precio con $ y los km.");
                res.setTextColor(BAD);
            } else {
                int vv = st.verdict(o.price, o.km);
                res.setText((vv == 2 ? "Conviene" : vv == 1 ? "Justo" : "No conviene") + " · viaje "
                        + (st.largo(o.km) ? "largo" : "corto") + " · " + Store.money(o.price) + " · "
                        + Store.one(o.km) + " km" + (o.min > 0 ? " · " + o.min + " min" : "")
                        + " · " + Store.money(o.price / o.km) + "/km");
                res.setTextColor(color(vv));
            }
        }));
        add(res);
    }
}
