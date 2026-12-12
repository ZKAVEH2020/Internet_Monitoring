package com.netguard.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Stores the user's purchased internet packages (private to this app, never sent anywhere). */
public final class PackageStore {
    private PackageStore() {}

    public static class Pkg {
        public long id;
        public long amount;      // price in Toman
        public long bytes;       // package volume in bytes
        public long dateMillis;  // purchase day, local midnight
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("netguard", Context.MODE_PRIVATE);
    }

    public static List<Pkg> load(Context c) {
        List<Pkg> out = new ArrayList<Pkg>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("packages", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pkg p = new Pkg();
                p.id = o.getLong("id");
                p.amount = o.getLong("amount");
                p.bytes = o.getLong("bytes");
                p.dateMillis = o.getLong("date");
                out.add(p);
            }
        } catch (JSONException e) {
            // corrupted data: return what we have
        }
        return out;
    }

    private static void save(Context c, List<Pkg> list) {
        JSONArray a = new JSONArray();
        for (Pkg p : list) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", p.id);
                o.put("amount", p.amount);
                o.put("bytes", p.bytes);
                o.put("date", p.dateMillis);
            } catch (JSONException e) {
                continue;
            }
            a.put(o);
        }
        sp(c).edit().putString("packages", a.toString()).apply();
    }

    public static void add(Context c, long amount, long bytes, long dateMillis) {
        List<Pkg> l = load(c);
        Pkg p = new Pkg();
        p.id = System.currentTimeMillis();
        p.amount = amount;
        p.bytes = bytes;
        p.dateMillis = dateMillis;
        l.add(p);
        save(c, l);
    }

    public static void remove(Context c, long id) {
        List<Pkg> l = load(c);
        List<Pkg> keep = new ArrayList<Pkg>();
        for (Pkg p : l) if (p.id != id) keep.add(p);
        save(c, keep);
    }
}
