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

    static final int BG = 0xFF0D0E0F, INK = 0xFFF1F3F1, MUTE = 0xFF9BA1A6, MINT = 0xFFB8F5D0,
            CARD = 0xFF24272B, OK = 0xFF7FE3A9, WARN = 0xFFFFD27A, BAD = 0xFFFF8F86;
    static final String[] TABS = {"Hoy", "Ofertas", "Nafta", "Gastos", "Ajustes"};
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

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF16181A);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            Button t = new Button(this);
            t.setText(TABS[i]);
            t.setAllCaps(false);
            t.setTextSize(13);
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

    Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    LinearLayout row(View... vs) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (View v : vs) r.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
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
        return withButton(text(s, 15, c, false), button("Borrar", v -> confirmDelete(list, ts)));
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
            case 1: ofertas(); break;
            case 2: nafta(); break;
            case 3: gastos(); break;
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

        if (serviceOn()) {
            add(text("Lector de ofertas activo: abrí Uber y te aviso en cada oferta.", 14, OK, false));
        } else {
            add(text("El lector de ofertas está apagado.", 16, WARN, true));
            add(button("Activar lector de ofertas", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
            note("En la lista buscá \"Cuentas del Chofer\" (a veces está dentro de \"Apps instaladas\" o \"Servicios descargados\") y activalo.");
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

    // ---------- OFERTAS ----------

    void ofertas() {
        long now = System.currentTimeMillis();
        String today = Store.dayKey(now);
        add(row(button("Hoy", v -> { semana = false; render(); }),
                button("Últimos 7 días", v -> { semana = true; render(); })));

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
            if (o.optBoolean("taken")) add(t);
            else add(withButton(t, button("Lo tomé", x -> { st.markTaken(ts); render(); })));
        }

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
        add(row(button("− una línea", v -> setLin(-1)), button("+ una línea", v -> setLin(1))));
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
        s1.setChecked(st.b("snd", true));
        s1.setOnCheckedChangeListener((btn, on) -> st.setB("snd", on));
        add(s1);
        Switch s2 = new Switch(this);
        s2.setText("Vibración en cada oferta");
        s2.setTextColor(INK);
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
