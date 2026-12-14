package com.zelaya.chofer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee el texto de la pantalla de Uber y saca precio, km y minutos de la oferta. */
public class OfferParser {

    public static class Offer {
        public double price;
        public double km;
        public int min;
    }

    private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern PRICE = Pattern.compile("(?:\\$|ARS)\\s?(\\d[\\d.,]*)", CI);
    // "4.304 ARS" (el monto antes de ARS), pero no "812 ARS/km"
    private static final Pattern PRICE_AFTER = Pattern.compile("(\\d[\\d.,]*\\d|\\d)\\s?ARS\\b(?!\\s*/)", CI);
    // "5 min (1,8 km)"
    private static final Pattern PAIR = Pattern.compile("(\\d{1,3})\\s*min\\.?[^\\d$A-Za-z]{0,8}?(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*km", CI);
    // "1,8 km · 5 min"
    private static final Pattern PAIR_REV = Pattern.compile("(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*km\\)?[^\\d$]{0,6}?(\\d{1,3})\\s*min", CI);
    private static final Pattern KM = Pattern.compile("(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*km\\b", CI);
    private static final Pattern MIN = Pattern.compile("(\\d{1,3})\\s*min\\b", CI);
    // "ARS 19,107.00, 26.2 km" (tarjetas de Reservas / Oportunidades)
    private static final Pattern CARD = Pattern.compile("(?:\\$|ARS)\\s?(\\d[\\d.,]*\\d)\\s*,?\\s*(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*km", CI);
    private static final Pattern OFFER_WORDS = Pattern.compile("aceptar|accept|confirmar|solicitud|viaje de", CI);

    /** Convierte "3.456,78", "3,456.78", "1,8" o "4.500" a número. */
    public static double num(String s) {
        if (s == null) return -1;
        s = s.trim();
        while (s.endsWith(".") || s.endsWith(",")) s = s.substring(0, s.length() - 1);
        if (s.isEmpty()) return -1;
        int lc = s.lastIndexOf(','), ld = s.lastIndexOf('.');
        if (lc >= 0 && ld >= 0) {
            if (lc > ld) s = s.replace(".", "").replace(',', '.');
            else s = s.replace(",", "");
        } else if (lc >= 0 || ld >= 0) {
            char sep = lc >= 0 ? ',' : '.';
            int last = Math.max(lc, ld);
            int decimals = s.length() - last - 1;
            int count = s.length() - s.replace(String.valueOf(sep), "").length();
            if (decimals == 3 || count > 1) {
                s = s.replace(String.valueOf(sep), "");
            } else {
                s = s.replace(sep, '.');
            }
        }
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // Pantallas de Uber que muestran plata y km pero no son ofertas (promos, tendencias, ganancias).
    private static final Pattern NOT_OFFER = Pattern.compile(
            "ganancias adicionales|viajes de usuarios|expandir los|ocultar niveles|tendencias de ganancias"
                    + "|c[oó]mo funciona|recompensas sobre la marcha", CI);
    // Señales de que terminó un viaje.
    private static final Pattern FIN = Pattern.compile(
            "\\bcalific(a|á|ar)\\b|viaje (completado|finalizado)|trip completed|rate (your )?rider", CI);

    private static final Pattern PER_KM = Pattern.compile("(\\d[\\d.,]*)\\s*ARS\\s*/\\s*km", CI);
    // Señales de que hay una oferta en pantalla: botón Aceptar / Me interesa, "ARS/km" o "7 min (2.2 km)".
    private static final Pattern ACCEPT = Pattern.compile(
            "\\b(aceptar|accept|me interesa)\\b|ARS\\s*/\\s*km|\\d{1,3}\\s*min\\.?\\s*\\(\\s*\\d", CI);

    /** Pantalla de promos/ganancias. Si tiene el botón Aceptar, es una oferta aunque el mapa de atrás tenga otros textos. */
    public static boolean isNotOffer(String text) {
        return text != null && NOT_OFFER.matcher(text).find() && !ACCEPT.matcher(text).find();
    }
    public static boolean isTripEnd(String text) { return text != null && FIN.matcher(text).find(); }

    public static Offer parse(String text) {
        if (text == null || text.isEmpty()) return null;
        if (isNotOffer(text)) return null;

        // Pantalla con varias tarjetas (lista de reservas): no es una oferta en vivo.
        Matcher cm = CARD.matcher(text);
        int cards = 0;
        double cp = 0, ck = 0;
        while (cm.find()) { cards++; cp = num(cm.group(1)); ck = num(cm.group(2)); }
        if (cards > 1) return null;
        if (cards == 1 && cp > 0 && ck > 0) {
            Offer o = new Offer();
            o.price = cp;
            o.km = ck;
            Matcher mm = MIN.matcher(text);
            if (mm.find()) o.min = Integer.parseInt(mm.group(1));
            return o;
        }

        double price = 0;
        Matcher m = PRICE.matcher(text);
        while (m.find()) {
            String after = text.substring(m.end(), Math.min(text.length(), m.end() + 3)).trim();
            if (after.startsWith("/")) continue; // "$800/km", "$5.000/h"
            double v = num(m.group(1));
            if (v > price) price = v;
        }
        m = PRICE_AFTER.matcher(text);
        while (m.find()) {
            double v = num(m.group(1));
            if (v > price) price = v;
        }

        double km = 0;
        int min = 0, pairs = 0;
        m = PAIR.matcher(text);
        while (m.find()) {
            pairs++;
            min += Integer.parseInt(m.group(1));
            km += Math.max(0, num(m.group(2)));
        }
        if (pairs == 0) {
            m = PAIR_REV.matcher(text);
            while (m.find()) {
                pairs++;
                km += Math.max(0, num(m.group(1)));
                min += Integer.parseInt(m.group(2));
            }
        }
        if (pairs == 0) {
            m = KM.matcher(text);
            while (m.find()) {
                double v = num(m.group(1));
                if (v > 0 && v < 300) km += v;
            }
            m = MIN.matcher(text);
            while (m.find()) min += Integer.parseInt(m.group(1));
            if (min == 0 && !OFFER_WORDS.matcher(text).find()) return null;
        }

        // Uber ya calcula "ARS/km est." con todos los km (buscar + viaje). Si la lectura se salteó
        // algún renglón de km, uso los km que salen de ese número.
        if (price > 0) {
            Matcher pk = PER_KM.matcher(text);
            if (pk.find()) {
                double v = num(pk.group(1));
                if (v > 50) {
                    double k2 = Math.round(price / v * 10) / 10.0;
                    if (km <= 0 || k2 > km * 1.1) km = k2;
                }
            }
        }
        if (price <= 0 || km <= 0) return null;
        Offer o = new Offer();
        o.price = price;
        o.km = km;
        o.min = min;
        return o;
    }
}
