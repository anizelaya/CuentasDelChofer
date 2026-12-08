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

    void setRaw(String s) {
        if (s.length() > 3000) s = s.substring(0, 3000);
        if (!s.equals(raw())) p.edit().putString("raw", s).apply();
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
