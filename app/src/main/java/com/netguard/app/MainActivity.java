package com.netguard.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    static final int REQ_VPN = 1;
    static final int REQ_PHONE = 2;
    static final int YELLOW = 0xFFFFCB05;
    static final int DARK = 0xFF1D1D1B;
    static final int GRAY = 0xFF757575;
    static final int RED = 0xFFD32F2F;
    static final int GREEN = 0xFF2E7D32;
    static final int BG = 0xFFF5F5F5;

    interface IntCb { void run(int i); }

    static class Item {
        int uid;
        String label;
        Drawable icon;
        String[] pkgs;
        long rx, tx;
        boolean blockable;
    }

    private final Handler handler = new Handler();

    private FrameLayout content;
    private View usageView, packView;
    private TextView tabUsage, tabPack;

    // usage tab
    private TextView vpnStatus, usageMsg, usageSummary;
    private Button accessBtn;
    private ListView listView;
    private UsageAdapter adapter;
    private int netType = ConnectivityManager.TYPE_MOBILE;
    private int period = 2; // 0 today, 1 last 7 days, 2 this Jalali month

    // package tab
    private TextView monthCost, activeText;
    private ProgressBar bar;
    private LinearLayout packList;
    private EditText inAmount, inVolume, inDate;
    private TextView unitBtn;
    private boolean unitGB = true;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView header = new TextView(this);
        header.setText("نت‌گارد");
        header.setTextSize(20);
        header.setTypeface(null, Typeface.BOLD);
        header.setTextColor(DARK);
        header.setBackgroundColor(YELLOW);
        header.setPadding(dp(16), dp(14), dp(16), dp(14));
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabUsage = makeTab("مصرف برنامه‌ها");
        tabPack = makeTab("بسته اینترنت");
        tabs.addView(tabUsage);
        tabs.addView(tabPack);
        root.addView(tabs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        usageView = buildUsageView();
        packView = buildPackView();
        content.addView(usageView);
        content.addView(packView);
        tabUsage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(0); }
        });
        tabPack.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(1); }
        });
        setContentView(root);
        showTab(0);

        if (Build.VERSION.SDK_INT < 29 && !UsageHelper.mobileReady(this)) {
            requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, REQ_PHONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadUsage();
        refreshPackages();
        updateVpnStatus();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        loadUsage();
        refreshPackages();
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_VPN) {
            if (result == RESULT_OK) {
                startService(new Intent(this, NetGuardVpnService.class));
                handler.postDelayed(new Runnable() {
                    @Override public void run() { updateVpnStatus(); }
                }, 700);
            } else {
                Toast.makeText(this, "بدون اجازهٔ VPN محلی، مسدودسازی کار نمی‌کند.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // ------------------------------------------------------------------ tabs

    private TextView makeTab(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(15);
        v.setPadding(dp(8), dp(12), dp(8), dp(12));
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return v;
    }

    private void showTab(int i) {
        usageView.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        packView.setVisibility(i == 1 ? View.VISIBLE : View.GONE);
        tabUsage.setBackgroundColor(i == 0 ? Color.WHITE : 0xFFE0E0E0);
        tabPack.setBackgroundColor(i == 1 ? Color.WHITE : 0xFFE0E0E0);
        tabUsage.setTypeface(null, i == 0 ? Typeface.BOLD : Typeface.NORMAL);
        tabPack.setTypeface(null, i == 1 ? Typeface.BOLD : Typeface.NORMAL);
        tabUsage.setTextColor(DARK);
        tabPack.setTextColor(DARK);
    }

    private LinearLayout segment(String[] labels, int sel, final IntCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] tv = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            tv[i] = new TextView(this);
            tv[i].setText(labels[i]);
            tv[i].setGravity(Gravity.CENTER);
            tv[i].setPadding(dp(8), dp(10), dp(8), dp(10));
            tv[i].setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tv[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    paintSegment(tv, idx);
                    cb.run(idx);
                }
            });
            row.addView(tv[i]);
        }
        paintSegment(tv, sel);
        return row;
    }

    private void paintSegment(TextView[] tv, int sel) {
        for (int i = 0; i < tv.length; i++) {
            tv[i].setBackgroundColor(i == sel ? YELLOW : 0xFFE0E0E0);
            tv[i].setTextColor(DARK);
            tv[i].setTypeface(null, i == sel ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    // ------------------------------------------------------------------ usage tab

    private View buildUsageView() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);

        vpnStatus = new TextView(this);
        vpnStatus.setTextSize(13);
        vpnStatus.setPadding(dp(12), dp(8), dp(12), dp(8));
        v.addView(vpnStatus);

        v.addView(segment(new String[]{"اینترنت همراه", "وای‌فای"}, 0, new IntCb() {
            @Override public void run(int i) {
                netType = (i == 0) ? ConnectivityManager.TYPE_MOBILE : ConnectivityManager.TYPE_WIFI;
                loadUsage();
            }
        }));
        v.addView(segment(new String[]{"امروز", "۷ روز اخیر", "این ماه"}, 2, new IntCb() {
            @Override public void run(int i) {
                period = i;
                loadUsage();
            }
        }));

        usageSummary = new TextView(this);
        usageSummary.setTextSize(14);
        usageSummary.setTypeface(null, Typeface.BOLD);
        usageSummary.setPadding(dp(12), dp(10), dp(12), dp(6));
        v.addView(usageSummary);

        usageMsg = new TextView(this);
        usageMsg.setTextSize(14);
        usageMsg.setTextColor(RED);
        usageMsg.setPadding(dp(12), dp(8), dp(12), dp(8));
        v.addView(usageMsg);

        accessBtn = new Button(this);
        accessBtn.setText("فعال‌سازی دسترسی به آمار مصرف");
        accessBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            }
        });
        v.addView(accessBtn);

        TextView hint = new TextView(this);
        hint.setText("برای قطع اینترنت یک برنامه، روی «مجاز» کنار آن ضربه بزنید. "
                + "مسدودسازی با VPN محلی انجام می‌شود و همزمان با فیلترشکن/VPN دیگر کار نمی‌کند.");
        hint.setTextSize(12);
        hint.setTextColor(GRAY);
        hint.setPadding(dp(12), dp(4), dp(12), dp(6));
        v.addView(hint);

        listView = new ListView(this);
        adapter = new UsageAdapter();
        listView.setAdapter(adapter);
        v.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return v;
    }

    private long[] range(int p) {
        long end = System.currentTimeMillis() + 3600000L;
        Calendar c = Calendar.getInstance();
        long start;
        if (p == 0) {
            start = midnight(c);
        } else if (p == 1) {
            c.add(Calendar.DAY_OF_YEAR, -6);
            start = midnight(c);
        } else {
            int[] j = Jalali.today();
            start = Jalali.dayStartMillis(j[0], j[1], 1);
        }
        return new long[]{start, end};
    }

    private long midnight(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void loadUsage() {
        if (!UsageHelper.hasUsageAccess(this)) {
            usageMsg.setText("برای دیدن مصرف برنامه‌ها باید «دسترسی به آمار مصرف» را برای نت‌گارد روشن کنید.");
            usageMsg.setVisibility(View.VISIBLE);
            accessBtn.setVisibility(View.VISIBLE);
            usageSummary.setText("");
            adapter.setData(new ArrayList<Item>());
            return;
        }
        accessBtn.setVisibility(View.GONE);
        if (netType == ConnectivityManager.TYPE_MOBILE && !UsageHelper.mobileReady(this)) {
            usageMsg.setText("برای آمار اینترنت همراه در این نسخهٔ اندروید، اجازهٔ «تلفن» لازم است.");
            usageMsg.setVisibility(View.VISIBLE);
        } else {
            usageMsg.setVisibility(View.GONE);
        }
        final int type = netType;
        final long[] r = range(period);
        new Thread(new Runnable() {
            @Override public void run() {
                List<Item> tmp = new ArrayList<Item>();
                String error = null;
                try {
                    tmp = buildItems(type, r[0], r[1]);
                } catch (Exception e) {
                    error = "خواندن آمار ممکن نشد: " + e.getClass().getSimpleName();
                }
                final List<Item> result = tmp;
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (err != null) {
                            usageMsg.setText(err);
                            usageMsg.setVisibility(View.VISIBLE);
                        }
                        long rx = 0, tx = 0;
                        for (Item it : result) { rx += it.rx; tx += it.tx; }
                        usageSummary.setText("مجموع: دریافت " + Fa.bytes(rx) + " · ارسال " + Fa.bytes(tx));
                        adapter.setData(result);
                    }
                });
            }
        }).start();
    }

    private List<Item> buildItems(int type, long start, long end) throws Exception {
        Map<Integer, long[]> map = UsageHelper.perUid(this, type, start, end);
        PackageManager pm = getPackageManager();
        Set<String> blocked = BlockStore.get(this);
        List<Item> out = new ArrayList<Item>();
        Set<String> seen = new HashSet<String>();
        for (Map.Entry<Integer, long[]> en : map.entrySet()) {
            long rx = en.getValue()[0];
            long tx = en.getValue()[1];
            if (rx + tx <= 0) continue;
            int uid = en.getKey();
            Item it = new Item();
            it.uid = uid;
            it.rx = rx;
            it.tx = tx;
            String[] pk = (uid >= 0) ? pm.getPackagesForUid(uid) : null;
            if (pk != null && pk.length > 0) {
                it.pkgs = pk;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pk[0], 0);
                    it.label = pm.getApplicationLabel(ai).toString();
                    it.icon = pm.getApplicationIcon(ai);
                } catch (PackageManager.NameNotFoundException e) {
                    it.label = pk[0];
                }
                for (String p : pk) seen.add(p);
                boolean self = false;
                for (String p : pk) if (p.equals(getPackageName())) self = true;
                it.blockable = uid >= 10000 && !self;
            } else if (uid == -4) {
                it.label = "برنامه‌های حذف‌شده";
            } else if (uid == -5) {
                it.label = "اشتراک اینترنت (هات‌اسپات)";
            } else {
                it.label = "سیستم (" + uid + ")";
            }
            out.add(it);
        }
        // blocked apps with no usage in this period must stay visible so they can be unblocked
        for (String p : blocked) {
            if (seen.contains(p)) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(p, 0);
                Item it = new Item();
                it.uid = ai.uid;
                it.label = pm.getApplicationLabel(ai).toString();
                it.icon = pm.getApplicationIcon(ai);
                it.pkgs = new String[]{p};
                it.blockable = true;
                out.add(it);
            } catch (PackageManager.NameNotFoundException e) {
                // uninstalled
            }
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                long x = a.rx + a.tx, y = b.rx + b.tx;
                return x < y ? 1 : (x > y ? -1 : 0);
            }
        });
        return out;
    }

    private boolean isBlocked(Item it, Set<String> s) {
        if (it.pkgs == null) return false;
        for (String p : it.pkgs) if (s.contains(p)) return true;
        return false;
    }

    private void toggle(Item it) {
        if (!it.blockable) return;
        Set<String> s = BlockStore.get(this);
        boolean now = isBlocked(it, s);
        for (String p : it.pkgs) {
            if (now) s.remove(p); else s.add(p);
        }
        BlockStore.set(this, s);
        applyVpn();
        adapter.notifyDataSetChanged();
        handler.postDelayed(new Runnable() {
            @Override public void run() { updateVpnStatus(); }
        }, 700);
    }

    private void applyVpn() {
        Intent i = VpnService.prepare(this);
        if (i != null) {
            if (!BlockStore.get(this).isEmpty()) startActivityForResult(i, REQ_VPN);
        } else {
            startService(new Intent(this, NetGuardVpnService.class));
        }
    }

    private void updateVpnStatus() {
        int n = BlockStore.get(this).size();
        if (n == 0) {
            vpnStatus.setText("هیچ برنامه‌ای مسدود نیست.");
            vpnStatus.setTextColor(GRAY);
        } else if (NetGuardVpnService.active) {
            vpnStatus.setText("مسدودسازی فعال است (" + Fa.digits("" + n) + " برنامه)");
            vpnStatus.setTextColor(GREEN);
        } else {
            vpnStatus.setText("مسدودسازی فعال نیست! (VPN دیگری روشن است یا اجازه داده نشده) — دوباره روی یک برنامه ضربه بزنید.");
            vpnStatus.setTextColor(RED);
        }
    }

    private class UsageAdapter extends BaseAdapter {
        private List<Item> data = new ArrayList<Item>();

        void setData(List<Item> d) {
            data = d;
            notifyDataSetChanged();
        }

        @Override public int getCount() { return data.size(); }
        @Override public Object getItem(int i) { return data.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            final Item it = data.get(pos);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            row.setBackgroundColor(Color.WHITE);

            ImageView iv = new ImageView(MainActivity.this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
            if (it.icon != null) iv.setImageDrawable(it.icon);
            row.addView(iv);

            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.setMarginStart(dp(10));
            cp.setMarginEnd(dp(10));
            col.setLayoutParams(cp);

            TextView name = new TextView(MainActivity.this);
            name.setText(it.label);
            name.setTextSize(15);
            name.setTypeface(null, Typeface.BOLD);
            name.setTextColor(DARK);
            col.addView(name);

            TextView detail = new TextView(MainActivity.this);
            detail.setText("دریافت: " + Fa.bytes(it.rx) + "   ارسال: " + Fa.bytes(it.tx));
            detail.setTextSize(12);
            detail.setTextColor(GRAY);
            col.addView(detail);

            TextView total = new TextView(MainActivity.this);
            total.setText("جمع: " + Fa.bytes(it.rx + it.tx));
            total.setTextSize(12);
            total.setTextColor(DARK);
            col.addView(total);
            row.addView(col);

            if (it.blockable) {
                boolean blocked = isBlocked(it, BlockStore.get(MainActivity.this));
                TextView btn = new TextView(MainActivity.this);
                btn.setText(blocked ? "مسدود" : "مجاز");
                btn.setTextColor(blocked ? Color.WHITE : DARK);
                btn.setGravity(Gravity.CENTER);
                btn.setPadding(dp(14), dp(8), dp(14), dp(8));
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(16));
                g.setColor(blocked ? RED : 0xFFE0E0E0);
                btn.setBackground(g);
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { toggle(it); }
                });
                row.addView(btn);
            }
            return row;
        }
    }

    // ------------------------------------------------------------------ package tab

    private View buildPackView() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(12), dp(12), dp(12), dp(24));
        sv.addView(v);

        monthCost = card(v, "");
        activeText = card(v, "");
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        v.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));

        TextView t = new TextView(this);
        t.setText("ثبت بستهٔ جدید");
        t.setTextSize(16);
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(16), 0, dp(4));
        v.addView(t);

        inAmount = field(v, "مبلغ پرداختی (تومان)", InputType.TYPE_CLASS_NUMBER);
        LinearLayout volRow = new LinearLayout(this);
        volRow.setOrientation(LinearLayout.HORIZONTAL);
        inVolume = new EditText(this);
        inVolume.setHint("حجم بسته");
        inVolume.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        volRow.addView(inVolume, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        unitBtn = new TextView(this);
        unitBtn.setText("گیگابایت");
        unitBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        unitBtn.setBackgroundColor(YELLOW);
        unitBtn.setTextColor(DARK);
        unitBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                unitGB = !unitGB;
                unitBtn.setText(unitGB ? "گیگابایت" : "مگابایت");
            }
        });
        volRow.addView(unitBtn);
        v.addView(volRow);

        inDate = field(v, "تاریخ خرید (شمسی، مثل ۱۴۰۵/۰۹/۱۶)", InputType.TYPE_CLASS_TEXT);
        inDate.setText(Jalali.format(System.currentTimeMillis()));

        Button save = new Button(this);
        save.setText("ثبت بسته");
        save.setBackgroundColor(YELLOW);
        save.setTextColor(DARK);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { savePackage(); }
        });
        v.addView(save);

        TextView lt = new TextView(this);
        lt.setText("بسته‌های ثبت‌شده");
        lt.setTextSize(16);
        lt.setTypeface(null, Typeface.BOLD);
        lt.setPadding(0, dp(16), 0, dp(4));
        v.addView(lt);

        packList = new LinearLayout(this);
        packList.setOrientation(LinearLayout.VERTICAL);
        v.addView(packList);

        TextView note = new TextView(this);
        note.setText("توضیح: مصرف‌شده از روی آمار اینترنت همراه همین گوشی، از ابتدای روز خرید تا اکنون حساب می‌شود "
                + "(هر گیگابایت = ۱۰۲۴ مگابایت). برای بسته‌های شبانه یا حجم‌های جدا، عدد ایرانسل ممکن است فرق کند.");
        note.setTextSize(12);
        note.setTextColor(GRAY);
        note.setPadding(0, dp(12), 0, 0);
        v.addView(note);
        return sv;
    }

    private TextView card(LinearLayout parent, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        t.setTextColor(DARK);
        t.setBackgroundColor(Color.WHITE);
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        parent.addView(t, lp);
        return t;
    }

    private EditText field(LinearLayout parent, String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        parent.addView(e);
        return e;
    }

    private void savePackage() {
        try {
            String a = Fa.toLatin(inAmount.getText().toString()).replaceAll("[^0-9]", "");
            if (a.length() == 0) { toast("مبلغ را وارد کنید."); return; }
            long amount = Long.parseLong(a);

            String vs = Fa.toLatin(inVolume.getText().toString()).replace(',', '.').trim();
            if (vs.length() == 0) { toast("حجم بسته را وارد کنید."); return; }
            double vol = Double.parseDouble(vs);
            if (vol <= 0) { toast("حجم باید بیشتر از صفر باشد."); return; }
            long bytes = (long) (vol * (unitGB ? 1073741824.0 : 1048576.0));

            String[] d = Fa.toLatin(inDate.getText().toString()).trim().split("/");
            if (d.length != 3) { toast("تاریخ را مثل ۱۴۰۵/۰۹/۱۶ وارد کنید."); return; }
            int jy = Integer.parseInt(d[0].trim());
            int jm = Integer.parseInt(d[1].trim());
            int jd = Integer.parseInt(d[2].trim());
            if (!Jalali.isValid(jy, jm, jd)) { toast("تاریخ معتبر نیست."); return; }

            PackageStore.add(this, amount, bytes, Jalali.dayStartMillis(jy, jm, jd));
            inAmount.setText("");
            inVolume.setText("");
            inDate.setText(Jalali.format(System.currentTimeMillis()));
            toast("بسته ثبت شد.");
            refreshPackages();
        } catch (NumberFormatException e) {
            toast("اعداد واردشده درست نیست.");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void refreshPackages() {
        final List<PackageStore.Pkg> all = PackageStore.load(this);
        Collections.sort(all, new Comparator<PackageStore.Pkg>() {
            @Override public int compare(PackageStore.Pkg a, PackageStore.Pkg b) {
                if (a.dateMillis != b.dateMillis) return a.dateMillis < b.dateMillis ? 1 : -1;
                return a.id < b.id ? 1 : (a.id > b.id ? -1 : 0);
            }
        });

        int[] now = Jalali.today();
        long sum = 0;
        for (PackageStore.Pkg p : all) {
            int[] j = Jalali.fromMillis(p.dateMillis);
            if (j[0] == now[0] && j[1] == now[1]) sum += p.amount;
        }
        monthCost.setText("هزینهٔ بسته‌های " + Jalali.MONTHS[now[1] - 1] + " "
                + Fa.digits("" + now[0]) + ":  " + Fa.money(sum));

        packList.removeAllViews();
        for (final PackageStore.Pkg p : all) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(Color.WHITE);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            TextView t = new TextView(this);
            t.setText(Jalali.format(p.dateMillis) + "  ·  " + Fa.bytes(p.bytes) + "  ·  " + Fa.money(p.amount));
            t.setTextSize(13);
            t.setTextColor(DARK);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = new TextView(this);
            del.setText("حذف");
            del.setTextColor(RED);
            del.setPadding(dp(10), dp(6), dp(10), dp(6));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    PackageStore.remove(MainActivity.this, p.id);
                    refreshPackages();
                }
            });
            row.addView(del);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(4);
            packList.addView(row, lp);
        }

        if (all.isEmpty()) {
            activeText.setText("هنوز بسته‌ای ثبت نشده است.");
            bar.setProgress(0);
            return;
        }
        final PackageStore.Pkg cur = all.get(0); // newest purchase = current package
        if (!UsageHelper.hasUsageAccess(this) || !UsageHelper.mobileReady(this)) {
            activeText.setText("بستهٔ فعلی: " + Fa.bytes(cur.bytes)
                    + "\nبرای محاسبهٔ مصرف، دسترسی آمار مصرف و (در اندروید ۷ تا ۹) اجازهٔ تلفن را بدهید.");
            bar.setProgress(0);
            return;
        }
        activeText.setText("در حال محاسبه…");
        new Thread(new Runnable() {
            @Override public void run() {
                long u = -1;
                try {
                    u = UsageHelper.mobileTotal(MainActivity.this, cur.dateMillis,
                            System.currentTimeMillis() + 3600000L);
                } catch (Exception e) {
                    u = -1;
                }
                final long used = u;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (used < 0) {
                            activeText.setText("خواندن آمار مصرف ممکن نشد.");
                            return;
                        }
                        long remain = Math.max(0, cur.bytes - used);
                        activeText.setText("بستهٔ فعلی (خرید " + Jalali.format(cur.dateMillis) + ")\n"
                                + "حجم کل: " + Fa.bytes(cur.bytes) + "\n"
                                + "مصرف‌شده: " + Fa.bytes(used) + "\n"
                                + "باقی‌مانده: " + Fa.bytes(remain));
                        bar.setProgress((int) Math.min(1000, (used * 1000L) / Math.max(1, cur.bytes)));
                    }
                });
            }
        }).start();
    }
}
