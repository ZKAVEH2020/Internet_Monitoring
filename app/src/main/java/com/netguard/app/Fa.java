package com.netguard.app;

import java.util.Locale;

/** Persian number/size formatting helpers. */
public final class Fa {
    private Fa() {}

    public static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append((char) ('\u06F0' + (c - '0')));
            else b.append(c);
        }
        return b.toString();
    }

    /** Converts Persian/Arabic digits and separators to plain ASCII. */
    public static String toLatin(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u06F0' && c <= '\u06F9') b.append((char) ('0' + (c - '\u06F0')));
            else if (c >= '\u0660' && c <= '\u0669') b.append((char) ('0' + (c - '\u0660')));
            else if (c == '\u066B') b.append('.');
            else if (c == '\u066C' || c == '\u060C') b.append(',');
            else b.append(c);
        }
        return b.toString();
    }

    public static String bytes(long v) {
        String r;
        if (v >= 1073741824L) r = String.format(Locale.US, "%.2f", v / 1073741824.0) + " گیگابایت";
        else if (v >= 1048576L) r = String.format(Locale.US, "%.1f", v / 1048576.0) + " مگابایت";
        else r = String.format(Locale.US, "%d", v / 1024) + " کیلوبایت";
        return digits(r).replace('.', '\u066B');
    }

    public static String money(long toman) {
        String s = String.format(Locale.US, "%,d", toman).replace(',', '\u066C');
        return digits(s) + " تومان";
    }
}
