package com.zelaya.chofer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Todo se guarda en el teléfono, en las preferencias de la app. */
public class Store {

    static final Locale AR = Locale.forLanguageTag("es-AR");
    static final Map<String, Double> DEF = new HashMap<>();

    static {
        DEF.put("minC", 850.0);     // mínimo $/km en viajes cortos
        DEF.put("minL", 650.0);     // mínimo $/km en viajes largos
        DEF.put("corte", 12.0);     // desde cuántos km es largo
        DEF.put("meta", 60000.0);
        DEF.put("tanque", 54.0);    // Onix Joy, aproximado
        DEF.put("lineas", 8.0);     // contalas con el tanque lleno
        DEF.put("kmL", 12.0);
        DEF.put("precio", 1400.0);
        DEF.put("desgaste", 35.0);
        DEF.put("lin", -1.0);       // líneas que se ven ahora (-1 = sin marcar)
    }

    private final SharedPreferences p;

    Store(Context c) {
        p = c.getApplicationContext().getSharedPreferences("chofer", Context.MODE_PRIVATE);
    }

    double get(String k) {
        Double def = DEF.get(k);
        return d(k, def == null ? 0 : def);
    }

    double d(String k, double def) {
        try {
            return Double.parseDouble(p.getString(k, String.valueOf(def)));
        } catch (Exception e) {
            return def;
        }
    }

    void setD(String k, double v) { p.edit().putString(k, String.valueOf(v)).apply(); }
    boolean b(String k, boolean def) { return p.getBoolean(k, def); }
    void setB(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }

    double meta() { return get("meta"); }
    double tanque() { return get("tanque"); }
    double lineas() { return get("lineas"); }
    double kmL() { return get("kmL"); }
    double precio() { return get("precio"); }

    double costKm() { return get("precio") / Math.max(get("kmL"), 1) + get("desgaste"); }
    boolean largo(double km) { return km > get("corte"); }

    double minFor(double km) {
        double v = largo(km) ? get("minL") : get("minC");
        return v > 0 ? v : 2 * costKm();
    }

    /** 2 = conviene, 1 = justo, 0 = no conviene */
    int verdict(double price, double km) {
        if (km <= 0) return 1;
        double pk = price / km, mn = minFor(km);
        return pk >= mn ? 2 : pk >= mn * 0.85 ? 1 : 0;
    }

    synchronized JSONArray list(String k) {
        try {
            return new JSONArray(p.getString(k, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    synchronized void saveList(String k, JSONArray a) { p.edit().putString(k, a.toString()).apply(); }

    synchronized void add(String k, JSONObject o, int cap) {
        JSONArray a = list(k);
        a.put(o);
        if (a.length() > cap) {
            JSONArray b = new JSONArray();
            for (int i = a.length() - cap; i < a.length(); i++) b.put(a.opt(i));
            a = b;
        }
        saveList(k, a);
    }

    synchronized void remove(String k, long ts) {
        JSONArray a = list(k), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("ts") != ts) b.put(o);
        }
        saveList(k, b);
    }

    long addOffer(OfferParser.Offer o, int v) {
        long ts = System.currentTimeMillis();
        try {
            JSONObject j = new JSONObject();
            j.put("ts", ts);
            j.put("m", o.price);
            j.put("km", o.km);
            j.put("min", o.min);
            j.put("v", v);
            j.put("taken", false);
            add("offers", j, 3000);
        } catch (Exception ignored) { }
        return ts;
    }

    void addTrip(long ts, double m, double km, int min, String src) {
        try {
            JSONObject j = new JSONObject();
            j.put("ts", ts);
            j.put("m", m);
            j.put("km", km);
            j.put("min", min);
            j.put("src", src);
            add("trips", j, 20000);
        } catch (Exception ignored) { }
    }

    /** Marca una oferta como tomada y la pasa a la lista de viajes. */
    synchronized void markTaken(long ts) {
        JSONArray a = list("offers");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optLong("ts") != ts) continue;
            if (o.optBoolean("taken")) return;
            try { o.put("taken", true); } catch (Exception ignored) { }
            saveList("offers", a);
            addTrip(ts, o.optDouble("m", 0), o.optDouble("km", 0), o.optInt("min", 0), "oferta");
            return;
        }
    }

    void addCarga(double l, double t, double la, double ld, double odo) {
        try {
            JSONObject j = new JSONObject();
            j.put("ts", System.currentTimeMillis());
            j.put("l", l);
            j.put("t", t);
            j.put("la", la);
            j.put("ld", ld);
            j.put("odo", odo);
            add("cargas", j, 2000);
        } catch (Exception ignored) { }
        setD("precio", Math.round(t / l));
        if (ld >= 0) setD("lin", ld);
    }

    void addGasto(String cat, double m, String nota) {
        try {
            JSONObject j = new JSONObject();
            j.put("ts", System.currentTimeMillis());
            j.put("cat", cat);
            j.put("m", m);
            j.put("nota", nota);
            add("gastos", j, 5000);
        } catch (Exception ignored) { }
    }

    /** Diagnóstico: cuándo fue la última vez que el lector vio la pantalla de Uber. */
    void seen(long ts, int chars) {
        if (ts - p.getLong("seenTs", 0) > 5000) p.edit().putLong("seenTs", ts).putInt("seenChars", chars).apply();
    }
    long seenTs() { return p.getLong("seenTs", 0); }
    int seenChars() { return p.getInt("seenChars", 0); }

    String raw() { return p.getString("raw", ""); }

    /** Último texto con plata y km que no se pudo entender como oferta. */
    String miss() { return p.getString("miss", ""); }

    void setMiss(String s) {
        if (s.length() > 3000) s = s.substring(0, 3000);
        p.edit().putString("miss", s).putLong("missTs", System.currentTimeMillis()).apply();
    }

    long missTs() { return p.getLong("missTs", 0); }

    String diag() { return p.getString("diag", ""); }

    void setDiag(String s) { if (!s.equals(diag())) p.edit().putString("diag", s).apply(); }

    synchronized void addDiagLog(String s) {
        JSONArray a = list("diaglog");
        a.put(s);
        JSONArray b = new JSONArray();
        for (int i = Math.max(0, a.length() - 12); i < a.length(); i++) b.put(a.opt(i));
        saveList("diaglog", b);
    }

    String diagLog() {
        JSONArray a = list("diaglog");
        StringBuilder sb = new StringBuilder();
        for (int i = a.length() - 1; i >= 0; i--) sb.append(a.optString(i)).append("\n----\n");
        return sb.toString();
    }

    void setRaw(String s) {
        if (s.length() > 3000) s = s.substring(0, 3000);
        if (!s.equals(raw())) p.edit().putString("raw", s).apply();
    }

    // ---------- PROMOS ----------

    static final String DIAS = "LMXJVSD";

    /** Carga las dos promos de esta semana la primera vez. */
    void seedPromos() {
        if (b("seeded", false)) return;
        setB("seeded", true);
        if (list("promos").length() > 0) return;
        addPromo("Mañana", "1111100", 6 * 60, 9 * 60, "2026-12-14", "2026-12-18",
                new int[][]{{12, 15720}, {19, 9170}, {30, 14410}});
        addPromo("Tarde", "1111000", 12 * 60, 20 * 60, "2026-12-14", "2026-12-17",
                new int[][]{{21, 21630}, {30, 9270}, {46, 16480}});
    }

    void addPromo(String nom, String dias, int desde, int hasta, String ini, String fin, int[][] lv) {
        try {
            JSONObject j = new JSONObject();
            j.put("id", System.currentTimeMillis() + list("promos").length());
            j.put("nom", nom);
            j.put("dias", dias);
            j.put("d", desde);
            j.put("h", hasta);
            j.put("ini", ini);
            j.put("fin", fin);
            JSONArray a = new JSONArray();
            for (int[] l : lv) a.put(new JSONArray().put(l[0]).put(l[1]));
            j.put("lv", a);
            j.put("aj", 0);
            add("promos", j, 50);
        } catch (Exception ignored) { }
    }

    synchronized void removePromo(long id) {
        JSONArray a = list("promos"), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("id") != id) b.put(o);
        }
        saveList("promos", b);
    }

    synchronized void adjustPromo(long id, int delta) {
        JSONArray a = list("promos");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optLong("id") != id) continue;
            try { o.put("aj", o.optInt("aj", 0) + delta); } catch (Exception ignored) { }
        }
        saveList("promos", a);
    }

    static String date(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** 0 = lunes ... 6 = domingo */
    static int dow(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    static int minuteOfDay(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    static boolean dayOk(JSONObject p, long ts) {
        String d = date(ts), dias = p.optString("dias", "1111111");
        int w = dow(ts);
        return d.compareTo(p.optString("ini")) >= 0 && d.compareTo(p.optString("fin")) <= 0
                && w < dias.length() && dias.charAt(w) == '1';
    }

    static boolean inWindow(JSONObject p, long ts) {
        int m = minuteOfDay(ts);
        return dayOk(p, ts) && m >= p.optInt("d") && m < p.optInt("h");
    }

    static int[][] levels(JSONObject p) {
        JSONArray a = p.optJSONArray("lv");
        if (a == null) return new int[0][2];
        int[][] r = new int[a.length()][2];
        for (int i = 0; i < a.length(); i++) {
            JSONArray l = a.optJSONArray(i);
            if (l != null) { r[i][0] = l.optInt(0); r[i][1] = l.optInt(1); }
        }
        return r;
    }

    /** Viajes que cuentan para la promo: los marcados como tomados + los que el lector vio terminar + el ajuste a mano. */
    int promoCount(JSONObject p) {
        int n = p.optInt("aj", 0);
        JSONArray tr = list("trips");
        java.util.List<Long> trips = new java.util.ArrayList<>();
        for (int i = 0; i < tr.length(); i++) {
            JSONObject o = tr.optJSONObject(i);
            if (o == null) continue;
            long ts = o.optLong("ts");
            trips.add(ts);
            if (inWindow(p, ts)) n++;
        }
        java.util.Collections.sort(trips);
        boolean[] used = new boolean[trips.size()];
        JSONArray f = list("fins");
        for (int i = 0; i < f.length(); i++) {
            long fts = f.optLong(i);
            boolean matched = false;
            for (int k = trips.size() - 1; k >= 0; k--) {
                long t = trips.get(k);
                if (!used[k] && t <= fts && fts - t < 150 * 60000L) { used[k] = true; matched = true; break; }
            }
            if (!matched && inWindow(p, fts)) n++;
        }
        return Math.max(0, n);
    }

    /** Promo activa ahora, o null. */
    JSONObject activePromo(long now) {
        JSONArray a = list("promos");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && inWindow(o, now)) return o;
        }
        return null;
    }

    /** "Te faltan X para $Y", o null si ya completó todo. */
    static String faltan(int n, int[][] lv) {
        for (int[] l : lv) if (n < l[0]) return "faltan " + (l[0] - n) + " para " + money(l[1]);
        return null;
    }

    /** El lector vio que terminó un viaje. */
    synchronized boolean addFin(long ts) {
        JSONArray a = list("fins");
        if (a.length() > 0 && ts - a.optLong(a.length() - 1) < 4 * 60000L) return false;
        a.put(ts);
        if (a.length() > 5000) {
            JSONArray b = new JSONArray();
            for (int i = a.length() - 5000; i < a.length(); i++) b.put(a.opt(i));
            a = b;
        }
        saveList("fins", a);
        return true;
    }

    /** La jornada cierra a las 5 de la mañana. */
    static String dayKey(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts - 5 * 3600000L);
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static String money(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) v = 0;
        return "$ " + NumberFormat.getIntegerInstance(AR).format(Math.round(v));
    }

    static String one(double v) { return String.format(AR, "%.1f", v); }

    static String plain(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
