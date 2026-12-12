package com.netguard.app;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Process;
import android.telephony.TelephonyManager;

import java.util.HashMap;
import java.util.Map;

/** Reads per-app data usage with the standard NetworkStatsManager API (no root). */
public final class UsageHelper {
    private UsageHelper() {}

    public static boolean hasUsageAccess(Context c) {
        AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int mode = a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** True when mobile statistics can be read on this Android version. */
    public static boolean mobileReady(Context c) {
        if (Build.VERSION.SDK_INT >= 29) return true;
        return c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static String subscriberId(Context c) {
        // Android 10+ accepts null; Android 7-9 needs the real subscriber id.
        if (Build.VERSION.SDK_INT >= 29) return null;
        if (!mobileReady(c)) return null;
        try {
            TelephonyManager t = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            return t.getSubscriberId();
        } catch (Exception e) {
            return null;
        }
    }

    /** uid -> {rxBytes, txBytes} for the given network type (TYPE_MOBILE / TYPE_WIFI). */
    public static Map<Integer, long[]> perUid(Context c, int type, long start, long end)
            throws Exception {
        NetworkStatsManager m = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
        String sub = (type == ConnectivityManager.TYPE_MOBILE) ? subscriberId(c) : null;
        NetworkStats stats = m.querySummary(type, sub, start, end);
        NetworkStats.Bucket b = new NetworkStats.Bucket();
        Map<Integer, long[]> map = new HashMap<Integer, long[]>();
        try {
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b);
                long[] v = map.get(b.getUid());
                if (v == null) {
                    v = new long[2];
                    map.put(b.getUid(), v);
                }
                v[0] += b.getRxBytes();
                v[1] += b.getTxBytes();
            }
        } finally {
            stats.close();
        }
        return map;
    }

    /** Total mobile-data bytes (all apps) in the period. */
    public static long mobileTotal(Context c, long start, long end) throws Exception {
        NetworkStatsManager m = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
        NetworkStats.Bucket b = m.querySummaryForDevice(
                ConnectivityManager.TYPE_MOBILE, subscriberId(c), start, end);
        return b.getRxBytes() + b.getTxBytes();
    }
}
