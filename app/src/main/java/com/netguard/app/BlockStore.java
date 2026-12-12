package com.netguard.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** Persists the set of package names whose internet access is blocked. */
public final class BlockStore {
    private BlockStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("netguard", Context.MODE_PRIVATE);
    }

    public static Set<String> get(Context c) {
        // getStringSet must not be modified directly, so always copy
        return new HashSet<String>(sp(c).getStringSet("blocked", new HashSet<String>()));
    }

    public static void set(Context c, Set<String> s) {
        sp(c).edit().putStringSet("blocked", new HashSet<String>(s)).apply();
    }
}
