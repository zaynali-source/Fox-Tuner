package com.zane.foxtuner;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Fox Tuner: fully native UI. All tuning logic stays in the helper module's ptctl.sh engine
 * (boot apply, powerhint overlay, foxd watcher); this app only reads state and sends settings.
 */
public class MainActivity extends Activity {
    // ---- tables --------------------------------------------------------------------------
    static final String[][] MODES = {{"battery", "Battery"}, {"normal", "Normal"}, {"performance", "Performance"}, {"extreme", "Extreme"}};
    static final String[][] CL = {{"little", "Little"}, {"big", "Big"}, {"prime", "Prime"}};
    static final String[] PR = {"Minimal", "Low", "Medium", "Maximum"};
    static final int[][] THR = {{6, 10, 15, 20}, {6, 10, 15, 20}, {0, 3, 10, 15}, {0, 3, 10, 15}};
    static final int[] SHIFT = {8, 5, 3, 0};
    static final long[][][] WIN = {
        {{1708800, 1593600, 1478400, 1344000}, {2016000, 1900800, 1843200, 1708800}, {2016000, 1900800, 1843200, 1708800}, {2016000, 1900800, 1843200, 1708800}},
        {{2073600, 1920000, 1824000, 1708800}, {2361600, 2188800, 2073600, 1920000}, {2572800, 2361600, 2188800, 2073600}, {2803200, 2707200, 2611200, 2572800}},
        {{1900800, 1766400, 1651200, 1459200}, {2304000, 2150400, 1900800, 1766400}, {2803200, 2668800, 2457600, 2304000}, {3014400, 2918400, 2803200, 2668800}}};
    static final long[][] GWMAX = {{684, 633, 500, 353}, {900, 835, 736, 684}, {950, 900, 835, 736}, {1100, 1000, 950, 900}};
    static final long[] GWMIN = {633, 500, 353, 255};
    static final long[][] FULL = {
        {364800, 441600, 595200, 787200, 902400, 1017600, 1113600, 1228800, 1344000, 1478400, 1593600, 1708800, 1843200, 1900800, 2016000},
        {480000, 633600, 787200, 940800, 1056000, 1190400, 1286400, 1401600, 1497600, 1593600, 1708800, 1824000, 1920000, 2073600, 2188800, 2361600, 2572800, 2611200, 2707200, 2803200},
        {480000, 633600, 787200, 960000, 1094400, 1209600, 1324800, 1459200, 1651200, 1766400, 1900800, 2150400, 2304000, 2457600, 2668800, 2803200, 2918400, 3014400}};
    static final long[] FULLGPU = {255, 353, 500, 633, 684, 736, 835, 900, 950, 1000, 1100};
    static final String[] CSDEF = {"background", "camera-daemon", "foreground", "foreground_window", "restricted", "surfaceflinger", "system-background", "top-app"};
    static final String[][] TH = {{"normal", "Normal"}, {"nolimits", "No Limits"}, {"highfps", "High FPS"}, {"mgame", "Mobile Game"}, {"tgame", "T-Game"}, {"hp-mgame", "HP Mobile Game"}, {"hp-normal", "HP Normal"}, {"cgame", "Cloud Game"}, {"yuanshen", "Yuanshen"}, {"class0", "Class 0"}, {"per-class0", "Per Class 0"}, {"per-normal", "Per Normal"}, {"per-video", "Per Video"}, {"video", "Video"}, {"cclassvideo", "C-class Video"}, {"videochat", "Video Chat"}, {"camera", "Camera"}, {"navigation", "Navigation"}, {"phone", "Phone"}, {"4k", "4K"}, {"arvr", "AR/VR"}, {"huanji", "Huanji"}, {"boost", "Boost"}, {"chg-only", "Charge only"}};
    static final String DIRSH = "${PT_DATA:-/data/adb/profiles_tuner}";

    // ---- state ---------------------------------------------------------------------------
    private final Map<String, String> S = new HashMap<>();
    private final Map<String, String> pend = new LinkedHashMap<>();
    private final Set<String> open = new HashSet<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private String view = "prof", cluster = "little";
    private boolean ready = false, failed = false;
    private String bkText = "no backup yet", bkPath = "";
    private boolean bkOk = false;
    private int dPw, dPh, dW, dH, dPd, dD;
    private String dOw = "", dOd = "";
    private Dialog countdown;
    private TextView cdMsg;

    private LinearLayout content, nav;
    private ScrollView scroll;
    private View dot;
    private android.widget.Switch master;

    // ---- lifecycle -----------------------------------------------------------------------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        S.put("active", "normal");
        S.put("opt.enabled", "1");
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        buildShell();
        render();
        reload(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ready && pend.isEmpty()) reload(false);
    }

    @Override
    protected void onDestroy() {
        flushNow();
        io.shutdown();
        super.onDestroy();
    }

    private void buildShell() {
        LinearLayout root = Ui.box(this, true);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);

        LinearLayout head = Ui.box(this, false);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 6));
        TextView title = Ui.tv(this, "Fox Tuner", 24, Ui.TXT, true);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dot = new View(this);
        head.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 9), Ui.dp(this, 9)));
        master = Ui.sw(this, true, on -> {
            S.put("opt.enabled", on ? "1" : "0");
            bg(() -> Sh.ctl("opt", "enabled", on ? "1" : "0"), null);
            toast(on ? "Profiles on" : "Profiles paused");
            tint(master, on);
        });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.leftMargin = Ui.dp(this, 12);
        head.addView(master, mp);
        root.addView(head);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = Ui.box(this, true);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 24));
        scroll.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        nav = Ui.box(this, false);
        nav.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        nav.setBackgroundColor(0xFF0E0E10);
        root.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }

    private void tint(android.widget.Switch s, boolean on) {
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(on ? Ui.ONTXT : 0xFFB0B0B5));
        s.setTrackTintList(android.content.res.ColorStateList.valueOf(on ? Ui.ON : 0xFF3A3A3F));
    }

    // ---- plumbing ------------------------------------------------------------------------
    private void bg(java.util.concurrent.Callable<String> job, Consumer<String> done) {
        try {
            io.execute(() -> {
                String r = "";
                try { r = job.call(); } catch (Exception ignored) { }
                final String res = r == null ? "" : r;
                if (done != null) ui.post(() -> done.accept(res));
            });
        } catch (Exception ignored) { }
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    private static Map<String, String> parse(String t) {
        Map<String, String> o = new HashMap<>();
        for (String l : t.split("\n")) {
            int i = l.indexOf('=');
            if (i > 0) o.put(l.substring(0, i), l.substring(i + 1).trim());
        }
        return o;
    }

    private void reload(boolean first) {
        bg(() -> {
            String out = Sh.ctl("get");
            if (out.isEmpty()) return "";
            Map<String, String> m = parse(out);
            String r = Sh.run("cd /proc/sys/walt 2>/dev/null && echo \"$(cat sched_upmigrate)|$(cat sched_downmigrate)\"").trim();
            String[] p = r.split("\\|");
            if (p.length == 2 && !p[0].isEmpty()) { out += "\nhw.upmig=" + p[0].trim() + "\nhw.dnmig=" + p[1].trim() + "\nhw.sched=1"; }
            String bi = Sh.ctl("backup-info");
            String live = Sh.run("for z in /sys/class/thermal/thermal_zone*; do read -r t < $z/type; read -r v < $z/temp; echo \"tz $t $v\"; done 2>/dev/null; for p in /sys/devices/system/cpu/cpufreq/policy*; do read -r f < $p/scaling_cur_freq; echo \"fr ${p##*/} $f\"; done 2>/dev/null");
            return out + "\n#BK\n" + bi + "\n#LIVE\n" + live;
        }, res -> {
            if (res.isEmpty()) { failed = !ready; render(); return; }
            String[] lv = res.split("\n#LIVE\n", 2);
            if (lv.length > 1) parseLive(lv[1]);
            String[] parts = lv[0].split("\n#BK\n", 2);
            Map<String, String> m = parse(parts[0]);
            if (parts[0].contains("hw.upmig=")) {
                // extra lines appended after the first get; parse() keeps the last occurrence
            }
            S.putAll(m);
            Map<String, String> bk = parts.length > 1 ? parse(parts[1]) : new HashMap<>();
            if (bk.get("path") != null) { bkOk = true; bkText = bk.get("time") != null ? bk.get("time") : "saved"; bkPath = bk.get("path"); }
            ready = true;
            failed = false;
            render();
        });
    }

    private double tCpu = -1, tGpu = -1;
    private String freqLine = "";

    private void parseLive(String t) {
        double c = -1, gp = -1;
        List<String> fr = new ArrayList<>();
        for (String l : t.split("\n")) {
            String[] p = l.trim().split("\\s+");
            try {
                if (p.length == 3 && p[0].equals("tz")) {
                    double v = Double.parseDouble(p[2]);
                    if (v > 1000) v /= 1000.0;
                    if (v < 1 || v > 150) continue;
                    if (p[1].startsWith("cpu")) c = Math.max(c, v);
                    else if (p[1].startsWith("gpu")) gp = Math.max(gp, v);
                } else if (p.length == 3 && p[0].equals("fr")) {
                    fr.add(String.format(java.util.Locale.US, "%.1f", Long.parseLong(p[2]) / 1e6));
                }
            } catch (Exception ignored) { }
        }
        tCpu = c; tGpu = gp;
        freqLine = fr.isEmpty() ? "" : String.join(" · ", fr) + " GHz";
    }

    private void setKey(String k, String v) {
        S.put(k, v);
        pend.put(k, v);
        ui.removeCallbacks(flushR);
        ui.postDelayed(flushR, 150);
    }

    private final Runnable flushR = this::flushNow;

    private void flushNow() {
        ui.removeCallbacks(flushR);
        if (pend.isEmpty()) return;
        final StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : pend.entrySet())
            sb.append(Sh.CTL).append(" setq ").append(Sh.q(e.getKey())).append(' ').append(Sh.q(e.getValue())).append("; ");
        sb.append(Sh.CTL).append(" apply");
        pend.clear();
        final String cmd = sb.toString();
        try { io.execute(() -> Sh.run(cmd)); } catch (Exception ignored) { }
    }

    private String g(String k, String d) { String v = S.get(k); return v == null ? d : v; }
    private boolean on(String k, boolean d) { String v = S.get(k); return v == null ? d : v.equals("1"); }

    private int modeIdx() { for (int i = 0; i < MODES.length; i++) if (MODES[i][0].equals(g("active", "normal"))) return i; return 1; }
    private String mode() { return MODES[modeIdx()][0]; }

    private List<String> roles() {
        List<String> r = new ArrayList<>();
        for (String s : g("hw.roles", "little big prime").trim().split("\\s+")) for (String[] c : CL) if (c[0].equals(s)) r.add(s);
        if (r.isEmpty()) r.addAll(Arrays.asList("little", "big", "prime"));
        return r;
    }
    private int roleIdx(String r) { for (int i = 0; i < CL.length; i++) if (CL[i][0].equals(r)) return i; return 0; }
    private String roleName(String r) { return CL[roleIdx(r)][1]; }

    private List<Long> nums(String k) {
        List<Long> o = new ArrayList<>();
        for (String s : g(k, "").trim().split("\\s+")) { try { if (!s.isEmpty()) o.add(Long.parseLong(s)); } catch (Exception ignored) { } }
        Collections.sort(o);
        return o;
    }

    private List<Long> freqs(String r) {
        if (r.equals("gpu")) {
            List<Long> o = new ArrayList<>();
            for (Long n : nums("hw.gpu.freqs")) o.add(Math.round(n / 1e6));
            if (o.isEmpty()) for (long f : FULLGPU) o.add(f);
            return o;
        }
        List<Long> l = nums("hw." + r + ".freqs");
        if (l.isEmpty()) for (long f : FULL[roleIdx(r)]) l.add(f);
        return l;
    }

    private List<Long> fb(List<Long> l, int m) {
        if (l.isEmpty()) return l;
        int top = Math.max(0, l.size() - 1 - SHIFT[m]);
        Set<Long> s = new LinkedHashSet<>();
        for (int i = 0; i < 4; i++) s.add(l.get(Math.max(0, top - i)));
        return new ArrayList<>(s);
    }

    private static List<Long> asList(long[] a) { List<Long> o = new ArrayList<>(); for (long x : a) o.add(x); return o; }

    private List<Long> winCpu(String r, int m) {
        List<Long> b = asList(WIN[roleIdx(r)][m]), l = freqs(r);
        return l.containsAll(b) ? b : fb(l, m);
    }

    private List<Long> winGpu(boolean max, int m) {
        List<Long> b = asList(max ? GWMAX[m] : GWMIN), l = freqs("gpu");
        if (l.containsAll(b)) return b;
        if (max) return fb(l, m);
        List<Long> o = new ArrayList<>(l.subList(0, Math.min(4, l.size())));
        Collections.reverse(o);
        return o;
    }

    private List<Long> winHs(String r) {
        List<Long> l = freqs(r);
        long d = r.equals("little") ? 1113600 : r.equals("big") ? 1190400 : 1459200;
        int i = l.indexOf(d);
        if (i < 0) i = l.size() / 2;
        int st = Math.max(0, Math.min(i - 1, l.size() - 4));
        return new ArrayList<>(l.subList(st, Math.min(l.size(), st + 4)));
    }

    private static String ghz(long k) { return String.format(java.util.Locale.US, "%.2f GHz", k / 1e6); }

    private String fmtV(String kind, String v) {
        if (v == null || v.isEmpty()) return "Auto";
        try {
            switch (kind) {
                case "cpu": case "hsf": return ghz(Long.parseLong(v));
                case "gmax": case "gmin": return String.valueOf(Math.round(Long.parseLong(v) / 1e6));
                default: return v;
            }
        } catch (Exception e) { return v; }
    }

    // ---- view building helpers -----------------------------------------------------------
    private LinearLayout card(String title, String swKey, boolean fold, boolean[] isOpenOut) {
        LinearLayout c = Ui.box(this, true);
        c.setBackground(Ui.rr(this, Ui.CARD, 22, Ui.LINE));
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = Ui.dp(this, 12);
        content.addView(c, p);

        LinearLayout hd = Ui.box(this, false);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        String arrow = fold ? (open.contains(swKey == null ? title : swKey) ? "  ▾" : "  ▸") : "";
        TextView t = Ui.tv(this, title.toUpperCase() + arrow, 11.5f, Ui.MUT, true);
        t.setLetterSpacing(0.08f);
        hd.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 32), 1f));
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (fold) {
            final String fk = swKey == null ? title : swKey;
            Ui.tap(t, () -> { if (!open.remove(fk)) open.add(fk); render(); });
        }
        boolean secOn = true;
        if (swKey != null) {
            final String sk = "sec." + swKey;
            secOn = swKey.equals("touch") ? g(sk, "0").equals("1") : !g(sk, "1").equals("0");
            if (swKey.equals("cpuset") || swKey.equals("sched")) secOn = g(sk, "0").equals("1");
            hd.addView(Ui.sw(this, secOn, v -> { setKey(sk, v ? "1" : "0"); render(); }));
        }
        c.addView(hd);
        if (isOpenOut != null) isOpenOut[0] = !fold || open.contains(swKey == null ? title : swKey);
        if (!secOn) c.setAlpha(0.55f);
        return c;
    }

    private void sub(LinearLayout p, String t) {
        TextView v = Ui.tv(this, t, 12, Ui.MUT, false);
        v.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        p.addView(v);
    }

    private void warn(LinearLayout p, String t) {
        TextView v = Ui.tv(this, t, 12, Ui.ACC, false);
        v.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 2));
        p.addView(v);
    }

    private void chipRow(LinearLayout p, List<String[]> items, String sel, Consumer<String> pick, Runnable more) {
        LinearLayout r = Ui.box(this, false);
        for (String[] it : items) {
            final String v = it[0];
            r.addView(Ui.chip(this, it[1], v.equals(sel), () -> pick.accept(v)), Ui.weight(this, 3));
        }
        if (more != null) {
            TextView m = Ui.chip(this, "⋯", false, more);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 44), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            r.addView(m, lp);
        }
        p.addView(r);
    }

    /** chips with the current value always visible + a ⋯ button listing every value. */
    private void chipsAll(LinearLayout p, List<String[]> items, String key, String kind) {
        String sel = g(key, "");
        List<String[]> it = new ArrayList<>(items);
        boolean found = false;
        for (String[] x : it) if (x[0].equals(sel)) found = true;
        if (!found && !it.isEmpty()) it.set(it.size() - 1, new String[]{sel, fmtV(kind, sel)});
        chipRow(p, it, sel, v -> { setKey(key, v); render(); }, () -> allSheet(key, kind));
    }

    private List<String[]> items(List<Long> l, boolean scale) {
        List<String[]> o = new ArrayList<>();
        for (long f : l) o.add(new String[]{String.valueOf(scale ? f * 1000000L : f), scale ? String.valueOf(f) : ghz(f)});
        return o;
    }

    // ---- render --------------------------------------------------------------------------
    private void render() {
        final int y = scroll.getScrollY();
        content.removeAllViews();
        dot.setBackground(Ui.rr(this, g("svc", "0").equals("1") ? Ui.OK : 0xFF555559, 5, 0));
        master.setChecked(on("opt.enabled", true));
        tint(master, master.isChecked());
        if (failed) {
            TextView b = Ui.tv(this, "Fox Tuner Helper module not responding. Install the helper in KernelSU / APatch, enable it, reboot and grant this app root.", 12.5f, Ui.ACC, false);
            b.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 12));
            content.addView(b);
        }
        switch (view) {
            case "disp": buildDisp(); break;
            case "sched": buildSched(); break;
            case "more": buildMore(); break;
            default: buildProfiles();
        }
        buildNav();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void buildNav() {
        nav.removeAllViews();
        String[][] tabs = {{"prof", "Profiles"}, {"disp", "Display"}, {"sched", "Scheduler"}, {"more", "More"}};
        for (String[] t : tabs) {
            final String id = t[0];
            boolean on = id.equals(view);
            TextView v = Ui.tv(this, t[1], 12.5f, on ? Ui.ONTXT : Ui.MUT, true);
            v.setGravity(Gravity.CENTER);
            v.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
            v.setBackground(on ? Ui.rr(this, Ui.ON, 16, 0) : null);
            Ui.tap(v, () -> {
                if (id.equals(view)) return;
                flushNow();
                view = id;
                scroll.scrollTo(0, 0);
                render();
                if (id.equals("disp")) loadDisp();
            });
            nav.addView(v, Ui.weight(this, 3));
        }
    }

    // ---- Profiles ------------------------------------------------------------------------
    private void buildProfiles() {
        final int m = modeIdx();
        final String md = mode();
        List<String> R = roles();
        if (!R.contains(cluster)) cluster = R.get(0);
        final String cl = cluster;

        // dashboard
        LinearLayout dash = Ui.box(this, true);
        dash.setBackground(Ui.rr(this, 0xFF1A1A1E, 26, 0x28FFFFFF));
        dash.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 16));
        TextView eb = Ui.tv(this, "CONTROL CENTER · " + (g("svc", "0").equals("1") ? "HELPER ACTIVE" : "STANDBY"), 10.5f, Ui.MUT, true);
        eb.setLetterSpacing(0.1f);
        dash.addView(eb);
        dash.addView(Ui.tv(this, "Your device,", 22, Ui.TXT, false));
        dash.addView(Ui.tv(this, "your control.", 22, Ui.TXT, true));
        LinearLayout row = Ui.box(this, false);
        row.setPadding(0, Ui.dp(this, 14), 0, 0);
        row.addView(metric("ACTIVE PROFILE", MODES[m][1], "tap below to switch"), Ui.weight(this, 4));
        String mx = g(md + "." + cl + ".max", "");
        long mxv = mx.isEmpty() ? winCpu(cl, m).get(0) : Long.parseLong(mx);
        row.addView(metric(roleName(cl).toUpperCase() + " MAX", String.format(java.util.Locale.US, "%.2f", mxv / 1e6), "GHz"), Ui.weight(this, 4));
        dash.addView(row);
        LinearLayout stats = Ui.box(this, false);
        stats.setPadding(0, Ui.dp(this, 8), 0, 0);
        android.content.Intent bi = registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        String batt = "—", bt = "—";
        if (bi != null) {
            int lvl = bi.getIntExtra("level", -1), sc = bi.getIntExtra("scale", 100), tp = bi.getIntExtra("temperature", -1);
            if (lvl >= 0) batt = (lvl * 100 / Math.max(1, sc)) + "%" + (bi.getIntExtra("plugged", 0) != 0 ? " ⚡" : "");
            if (tp > 0) bt = String.format(java.util.Locale.US, "%.1f°", tp / 10.0);
        }
        stats.addView(statTile("BATTERY", batt + "  " + bt), Ui.weight(this, 4));
        stats.addView(statTile("CPU TEMP", tCpu > 0 ? String.format(java.util.Locale.US, "%.0f°C", tCpu) : "—"), Ui.weight(this, 4));
        stats.addView(statTile("GPU TEMP", tGpu > 0 ? String.format(java.util.Locale.US, "%.0f°C", tGpu) : "—"), Ui.weight(this, 4));
        dash.addView(stats);
        if (!freqLine.isEmpty()) {
            TextView fl = Ui.tv(this, "NOW  " + freqLine + "  ·  tap card to refresh", 11, Ui.MUT, false);
            fl.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
            dash.addView(fl);
        }
        Ui.tap(dash, () -> { reload(false); toast("Refreshed"); });
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.bottomMargin = Ui.dp(this, 16);
        content.addView(dash, dp);

        // mode switcher
        LinearLayout seg = Ui.box(this, false);
        seg.setBackground(Ui.rr(this, Ui.CARD, 18, Ui.LINE));
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        for (String[] mm : MODES) {
            final String id = mm[0];
            boolean sel = id.equals(md);
            TextView t = Ui.tv(this, mm[1], 11.5f, sel ? Ui.ONTXT : Ui.TXT, true);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
            t.setBackground(sel ? Ui.rr(this, Ui.ON, 14, 0) : null);
            Ui.tap(t, () -> {
                flushNow();
                S.put("active", id);
                render();
                bg(() -> Sh.ctl("mode", id), null);
            });
            seg.addView(t, Ui.weight(this, 1));
        }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.bottomMargin = Ui.dp(this, 12);
        content.addView(seg, sp);

        // threshold
        LinearLayout c = card("Frequency threshold", "threshold", false, null);
        List<String[]> th = new ArrayList<>();
        for (int v : THR[m]) th.add(new String[]{String.valueOf(v), String.valueOf(v)});
        chipsAll(c, th, md + ".threshold", "thr");

        // cluster tabs
        LinearLayout tabs = Ui.box(this, false);
        tabs.setBackground(Ui.rr(this, Ui.CARD, 18, Ui.LINE));
        tabs.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        for (String r : R) {
            final String id = r;
            boolean sel = r.equals(cl);
            TextView t = Ui.tv(this, roleName(r), 12.5f, sel ? Ui.ONTXT : Ui.TXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            t.setBackground(sel ? Ui.rr(this, Ui.ON, 14, 0) : null);
            Ui.tap(t, () -> { cluster = id; render(); });
            tabs.addView(t, Ui.weight(this, 1));
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.bottomMargin = Ui.dp(this, 12);
        content.addView(tabs, tp);

        // priority
        c = card("Cluster priority", "priority", false, null);
        List<String[]> pr = new ArrayList<>();
        for (int i = 0; i < PR.length; i++) pr.add(new String[]{String.valueOf(i), PR[i]});
        final String pk = md + "." + cl + ".prio";
        chipRow(c, pr, g(pk, ""), v -> { setKey(pk, v); render(); }, null);
        if (g("hw." + cl + ".corectl", "1").equals("0")) warn(c, "No core_ctl for this cluster on this kernel.");

        // max freq
        c = card("Max frequency", "freq", false, null);
        chipsAll(c, items(winCpu(cl, m), false), md + "." + cl + ".max", "cpu");

        // governor
        boolean[] o = new boolean[1];
        c = card("Governor · WALT", "gov", true, o);
        if (o[0]) {
            if (g("hw." + cl + ".walt", "1").equals("0")) warn(c, "WALT tunables not found for this cluster.");
            sub(c, "Hispeed frequency");
            chipsAll(c, items(winHs(cl), false), md + "." + cl + ".hsfreq", "hsf");
            sub(c, "Hispeed load");
            List<String[]> hl = new ArrayList<>();
            for (int v : new int[]{80, 85, 90, 95}) hl.add(new String[]{String.valueOf(v), String.valueOf(v)});
            chipsAll(c, hl, md + "." + cl + ".hsload", "hsl");
        }

        // gpu
        c = card("GPU", "gpu", true, o);
        if (o[0]) {
            if (g("hw.gpu.ok", "1").equals("0")) warn(c, "GPU devfreq not found.");
            else {
                sub(c, "Maximum · MHz");
                chipsAll(c, items(winGpu(true, m), true), md + ".gpu.max", "gmax");
                sub(c, "Minimum · MHz");
                chipsAll(c, items(winGpu(false, m), true), md + ".gpu.min", "gmin");
            }
        }

        // thermal
        c = card("Thermal", "thermal", false, null);
        String th0 = g(md + ".thermal", "default");
        String thIdx = S.get("thermal." + th0);
        String thSub = th0.equals("default") ? "ROM default" : thName(th0) + (thIdx == null || thIdx.isEmpty() ? " · index not set" : "");
        c.addView(rowText("Thermal profile", thSub, "›", this::thermalSheet));

        // touch
        c = card("Touch", null, false, null);
        final boolean tg = g("sec.touch", "0").equals("1");
        boolean tm = g(md + ".touch", "0").equals("1");
        c.addView(rowSwitch("High touch sampling", tg ? "Always on" : "Only in " + MODES[m][1], tm || tg, v -> {
            if (tg) { toast("Already on for all profiles"); render(); return; }
            setKey(md + ".touch", v ? "1" : "0"); render();
        }));
        c.addView(rowSwitch("Always on", "All profiles", tg, v -> { setKey("sec.touch", v ? "1" : "0"); render(); }));
        if (g("hw.touch", "1").equals("0")) warn(c, "bump_sample_rate node not found.");
    }

    private View statTile(String label, String val) {
        LinearLayout b = Ui.box(this, true);
        b.setBackground(Ui.rr(this, 0x10FFFFFF, 14, 0x14FFFFFF));
        b.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        TextView l = Ui.tv(this, label, 9, Ui.MUT, true);
        l.setLetterSpacing(0.08f);
        b.addView(l);
        TextView v = Ui.tv(this, val, 13.5f, Ui.TXT, true);
        v.setSingleLine(true);
        b.addView(v);
        return b;
    }

    private View metric(String label, String big, String small) {
        LinearLayout b = Ui.box(this, true);
        b.setBackground(Ui.rr(this, 0x14FFFFFF, 18, 0x18FFFFFF));
        b.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        TextView l = Ui.tv(this, label, 9.5f, Ui.MUT, true);
        l.setLetterSpacing(0.08f);
        b.addView(l);
        b.addView(Ui.tv(this, big, 22, Ui.TXT, true));
        b.addView(Ui.tv(this, small, 11, Ui.MUT, false));
        return b;
    }

    private View rowText(String title, String subt, String right, Runnable r) {
        LinearLayout row = Ui.box(this, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        LinearLayout t = Ui.box(this, true);
        t.addView(Ui.tv(this, title, 15, Ui.TXT, true));
        if (subt != null && !subt.isEmpty()) t.addView(Ui.tv(this, subt, 12, Ui.MUT, false));
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) row.addView(Ui.tv(this, right, 20, Ui.MUT, false));
        if (r != null) Ui.tap(row, r);
        return row;
    }

    private View rowSwitch(String title, String subt, boolean on, Consumer<Boolean> cb) {
        LinearLayout row = Ui.box(this, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        LinearLayout t = Ui.box(this, true);
        t.addView(Ui.tv(this, title, 15, Ui.TXT, true));
        if (subt != null && !subt.isEmpty()) t.addView(Ui.tv(this, subt, 12, Ui.MUT, false));
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.sw(this, on, cb));
        return row;
    }

    private String thName(String n) { for (String[] t : TH) if (t[0].equals(n)) return t[1]; return n; }

    // ---- sheets --------------------------------------------------------------------------
    private Dialog sheetDialog(String title, String msg) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout b = Ui.box(this, true);
        b.setBackground(Ui.rr(this, 0xFF1A1A1D, 26, Ui.LINE));
        b.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        b.addView(Ui.tv(this, title, 18, Ui.TXT, true));
        if (msg != null) {
            TextView m = Ui.tv(this, msg, 13, Ui.MUT, false);
            m.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            b.addView(m);
        }
        d.setContentView(b);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    private LinearLayout sheetBody(Dialog d) { return (LinearLayout) ((ViewGroup) d.getWindow().getDecorView().findViewById(android.R.id.content)).getChildAt(0); }

    private void confirm(String title, String msg, String ok, Runnable r) {
        final Dialog d = sheetDialog(title, msg);
        LinearLayout b = sheetBody(d);
        LinearLayout a = Ui.box(this, false);
        a.setPadding(0, Ui.dp(this, 10), 0, 0);
        a.addView(Ui.chip(this, "Cancel", false, d::dismiss), Ui.weight(this, 4));
        a.addView(Ui.chip(this, ok, true, () -> { d.dismiss(); r.run(); }), Ui.weight(this, 4));
        b.addView(a);
        d.show();
    }

    private void pickSheet(String title, String msg, List<String[]> opts, String sel, Consumer<String> pick) {
        final Dialog d = sheetDialog(title, msg);
        LinearLayout b = sheetBody(d);
        ScrollView sv = new ScrollView(this);
        LinearLayout l = Ui.box(this, true);
        View selView = null;
        for (String[] o : opts) {
            final String v = o[0];
            boolean on = v.equals(sel);
            TextView t = Ui.tv(this, (on ? "●  " : "○  ") + o[1], 15, on ? Ui.TXT : 0xFFC9C9CE, on);
            t.setPadding(Ui.dp(this, 6), Ui.dp(this, 13), Ui.dp(this, 6), Ui.dp(this, 13));
            Ui.tap(t, () -> { d.dismiss(); pick.accept(v); });
            l.addView(t);
            if (on) selView = t;
        }
        sv.addView(l);
        b.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.min(Ui.dp(this, 380), getResources().getDisplayMetrics().heightPixels / 2)));
        d.show();
        final View fv = selView;
        if (fv != null) sv.post(() -> sv.scrollTo(0, Math.max(0, fv.getTop() - Ui.dp(this, 120))));
    }

    private void allSheet(String key, String kind) {
        List<String[]> o = new ArrayList<>();
        String title;
        switch (kind) {
            case "thr": for (int i = 0; i <= 20; i++) o.add(new String[]{"" + i, "" + i}); title = "Frequency threshold"; break;
            case "cpu": case "hsf": {
                List<Long> l = freqs(cluster);
                for (int i = l.size() - 1; i >= 0; i--) o.add(new String[]{"" + l.get(i), ghz(l.get(i))});
                title = roleName(cluster) + (kind.equals("cpu") ? " max frequency" : " hispeed frequency");
                break;
            }
            case "hsl": for (int v : new int[]{100, 95, 90, 85, 80, 75, 70, 65, 60, 50, 40, 30, 20, 10, 1}) o.add(new String[]{"" + v, "" + v}); title = "Hispeed load"; break;
            default: {
                List<Long> l = freqs("gpu");
                for (int i = l.size() - 1; i >= 0; i--) o.add(new String[]{"" + (l.get(i) * 1000000L), l.get(i) + " MHz"});
                title = kind.equals("gmax") ? "GPU maximum" : "GPU minimum";
            }
        }
        pickSheet(title, null, o, g(key, ""), v -> { setKey(key, v); render(); });
    }

    private void thermalSheet() {
        final String md = mode();
        final String cur = g(md + ".thermal", "default");
        final Dialog d = sheetDialog("Thermal profile", MODES[modeIdx()][1] + " mode · writes thermal_message/sconfig. Set the index (0–20) each profile uses on your ROM.");
        LinearLayout b = sheetBody(d);
        ScrollView sv = new ScrollView(this);
        LinearLayout l = Ui.box(this, true);
        l.addView(thermalRow(d, "default", "ROM default", "leave untouched", cur));
        for (String[] t : TH) {
            String i = S.get("thermal." + t[0]);
            l.addView(thermalRow(d, t[0], t[1], i != null && !i.isEmpty() ? "sconfig " + i : "index not set", cur));
        }
        sv.addView(l);
        b.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.min(Ui.dp(this, 380), getResources().getDisplayMetrics().heightPixels / 2)));
        LinearLayout a = Ui.box(this, false);
        a.setPadding(0, Ui.dp(this, 10), 0, 0);
        a.addView(Ui.chip(this, "Detect", false, () -> { d.dismiss(); detect(); }), Ui.weight(this, 4));
        a.addView(Ui.chip(this, "Done", true, d::dismiss), Ui.weight(this, 4));
        b.addView(a);
        d.show();
    }

    private View thermalRow(final Dialog d, final String n, String label, String subt, String cur) {
        LinearLayout row = Ui.box(this, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        boolean on = n.equals(cur);
        LinearLayout t = Ui.box(this, true);
        t.addView(Ui.tv(this, (on ? "●  " : "○  ") + label, 15, on ? Ui.TXT : 0xFFC9C9CE, on));
        t.addView(Ui.tv(this, "     " + subt, 11.5f, Ui.MUT, false));
        Ui.tap(t, () -> {
            if (!n.equals("default")) { String i = S.get("thermal." + n); if (i == null || i.isEmpty()) { toast("Set an index first"); return; } }
            setKey(mode() + ".thermal", n);
            d.dismiss();
            render();
            toast("Thermal: " + (n.equals("default") ? "ROM default" : thName(n)));
        });
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!n.equals("default")) {
            TextView ix = Ui.chip(this, "idx", false, () -> {
                d.dismiss();
                List<String[]> o = new ArrayList<>();
                o.add(new String[]{"", "—"});
                for (int i = 0; i <= 20; i++) o.add(new String[]{"" + i, "" + i});
                pickSheet(thName(n) + " index", "sconfig value for this profile", o, g("thermal." + n, ""), v -> {
                    if (v.isEmpty()) S.remove("thermal." + n); else S.put("thermal." + n, v);
                    bg(() -> Sh.ctl("tmap", n, v), null);
                    thermalSheet();
                });
            });
            row.addView(ix, new LinearLayout.LayoutParams(Ui.dp(this, 56), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return row;
    }

    private void detect() {
        toast("Detecting… ~45 s, keep screen on");
        bg(() -> {
            Sh.ctl("detect");
            StringBuilder res = new StringBuilder();
            for (int i = 0; i < 30; i++) {
                try { Thread.sleep(2500); } catch (Exception ignored) { }
                String r = Sh.ctl("detect-status");
                if (r.contains("done")) {
                    int n = 0;
                    for (String l : r.split("\n")) {
                        String[] p = l.split("=", 2);
                        if (p.length == 2 && !p[1].isEmpty()) {
                            for (String[] t : TH) if (t[0].equals(p[1]) && g("thermal." + t[0], "").isEmpty()) {
                                Sh.ctl("tmap", t[0], p[0]);
                                res.append(t[0]).append('=').append(p[0]).append('\n');
                                n++;
                            }
                        }
                    }
                    return "done\n" + res;
                }
            }
            return "timeout";
        }, r -> {
            int n = 0;
            for (String l : r.split("\n")) { String[] p = l.split("=", 2); if (p.length == 2) { S.put("thermal." + p[0], p[1]); n++; } }
            toast(n > 0 ? "Detected " + n + " indexes" : "ROM logs nothing; set indexes manually");
            render();
            thermalSheet();
        });
    }

    // ---- Scheduler -----------------------------------------------------------------------
    private void buildSched() {
        LinearLayout c = card("Scheduler", "sched", false, null);
        if (g("hw.sched", "1").equals("0")) warn(c, "/proc/sys/walt not found on this kernel.");
        String ru = g("rom.upmig", g("hw.upmig", "")), rdn = g("rom.dnmig", g("hw.dnmig", ""));
        String[] cu = ru.trim().split("\\s+"), cd = rdn.trim().split("\\s+");
        TextView cap = Ui.tv(this, "TASK MIGRATION · % load at which a task moves to a bigger (up) or smaller (down) cluster. Auto keeps the ROM values.", 11, Ui.MUT, true);
        cap.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        c.addView(cap);
        c.addView(Ui.tv(this, "ROM default  UP " + ru.trim().replaceAll("\\s+", " / ") + "  ·  DOWN " + rdn.trim().replaceAll("\\s+", " / ") + (g("rom.upmig", "").isEmpty() ? "  (current; ROM snapshot is taken on next boot)" : ""), 13, Ui.TXT, true));
        migRow(c, "Up · Little → Big", "sched.up1", cu.length > 0 ? cu[0] : "", 40, 100);
        migRow(c, "Up · Big → Prime", "sched.up2", cu.length > 1 ? cu[1] : "", 40, 100);
        migRow(c, "Down · Big → Little", "sched.dn1", cd.length > 0 ? cd[0] : "", 30, 100);
        migRow(c, "Down · Prime → Big", "sched.dn2", cd.length > 1 ? cd[1] : "", 30, 100);
        TextView f = Ui.tv(this, "Applies to all profiles. Saved only when you move a slider; Auto writes nothing.", 11.5f, Ui.MUT, false);
        f.setPadding(0, Ui.dp(this, 10), 0, 0);
        c.addView(f);

        // cpuset
        boolean[] o = new boolean[1];
        c = card("Cpuset", "cpuset", true, o);
        if (o[0]) {
            if (g("hw.cs", "1").equals("0")) { warn(c, "cpuset not found on this ROM."); return; }
            if (g("rom.cs.top-app", "").isEmpty() && g("rom.cs." + csGroups().get(0), "").isEmpty()) warn(c, "ROM defaults are captured on the next reboot (before profiles apply).");
            TextView rs = Ui.tv(this, "Reset", 12.5f, Ui.ACC, true);
            rs.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            Ui.tap(rs, () -> { bg(() -> { Sh.ctl("resetcs"); return ""; }, x -> reload(false)); toast("Cpuset reset"); });
            c.addView(rs);
            int n = ncpu();
            for (final String grp : csGroups()) {
                String rc = g("rom.cs." + grp, "");
                sub(c, grp.substring(0, 1).toUpperCase() + grp.substring(1) + (rc.isEmpty() ? "" : "   ·   ROM default " + rc));
                final List<Integer> sel = csSel(grp);
                LinearLayout r = Ui.box(this, false);
                for (int i = 0; i < n; i++) {
                    final int cpu = i;
                    r.addView(Ui.chip(this, "" + i, sel.contains(i), () -> {
                        List<Integer> ns = new ArrayList<>(sel);
                        if (ns.contains(cpu)) ns.remove(Integer.valueOf(cpu)); else ns.add(cpu);
                        if (ns.isEmpty()) { toast("Keep at least one CPU"); return; }
                        Collections.sort(ns);
                        StringBuilder sb = new StringBuilder();
                        for (int x : ns) { if (sb.length() > 0) sb.append(','); sb.append(x); }
                        setKey("cs." + grp, sb.toString());
                        render();
                    }), Ui.weight(this, 2));
                }
                c.addView(r);
            }
        }
    }

    private void migRow(LinearLayout p, String title, final String key, String rom, final int lo, final int hi) {
        String cv = g(key, "");
        boolean auto = cv.isEmpty();
        int romN = -1;
        try { romN = Integer.parseInt(rom.trim()); } catch (Exception ignored) { }
        int base = auto ? (romN >= 0 ? romN : lo) : Integer.parseInt(cv);
        int steps = (hi - lo) / 5;
        int idx = Math.max(0, Math.min(steps, Math.round((base - lo) / 5f)));
        LinearLayout head = Ui.box(this, false);
        head.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout t = Ui.box(this, true);
        t.addView(Ui.tv(this, title, 14, Ui.TXT, true));
        t.addView(Ui.tv(this, "ROM default · " + (romN >= 0 ? romN + "%" : "not captured yet"), 11.5f, Ui.MUT, false));
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView out = Ui.tv(this, auto ? "AUTO" : cv + "%", 15, Ui.TXT, true);
        head.addView(out);
        p.addView(head);
        LinearLayout ctl = Ui.box(this, false);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        final SeekBar sb = new SeekBar(this);
        sb.setMax(steps);
        sb.setProgress(idx);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ON));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ON));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) out.setText((lo + v * 5) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { setKey(key, String.valueOf(lo + s.getProgress() * 5)); render(); }
        });
        ctl.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView a = Ui.chip(this, "Auto", auto, () -> { setKey(key, ""); render(); });
        ctl.addView(a, new LinearLayout.LayoutParams(Ui.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        p.addView(ctl);
    }

    private List<String> csGroups() {
        String[] g = g("hw.cs.groups", "").trim().split("\\s+");
        List<String> o = new ArrayList<>();
        for (String s : g) if (!s.isEmpty()) o.add(s);
        if (o.isEmpty()) o.addAll(Arrays.asList(CSDEF));
        return o;
    }

    private List<Integer> csSel(String grp) {
        String v = g("cs." + grp, g("cs.cur." + grp, ""));
        List<Integer> o = new ArrayList<>();
        if (v.isEmpty()) return o;
        for (String p : v.split(",")) {
            if (p.isEmpty()) continue;
            try {
                if (p.contains("-")) { String[] ab = p.split("-"); for (int i = Integer.parseInt(ab[0]); i <= Integer.parseInt(ab[1]); i++) o.add(i); }
                else o.add(Integer.parseInt(p));
            } catch (Exception ignored) { }
        }
        return o;
    }

    private int ncpu() {
        String[] p = g("hw.present", "0-7").split("-");
        try { return Integer.parseInt(p[p.length - 1].trim()) + 1; } catch (Exception e) { return 8; }
    }

    // ---- Display -------------------------------------------------------------------------
    private void loadDisp() {
        bg(() -> Sh.run("wm size; wm density"), t -> {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("Physical size: (\\d+)x(\\d+)").matcher(t);
            if (m.find()) { dPw = Integer.parseInt(m.group(1)); dPh = Integer.parseInt(m.group(2)); }
            m = java.util.regex.Pattern.compile("Override size: (\\d+)x(\\d+)").matcher(t);
            if (m.find()) { dOw = m.group(1) + "x" + m.group(2); dW = Integer.parseInt(m.group(1)); dH = Integer.parseInt(m.group(2)); }
            else { dOw = ""; dW = dPw; dH = dPh; }
            m = java.util.regex.Pattern.compile("Physical density: (\\d+)").matcher(t);
            if (m.find()) dPd = Integer.parseInt(m.group(1));
            m = java.util.regex.Pattern.compile("Override density: (\\d+)").matcher(t);
            if (m.find()) { dOd = m.group(1); dD = Integer.parseInt(dOd); } else { dOd = ""; dD = dPd; }
            if (view.equals("disp")) render();
        });
    }

    private void buildDisp() {
        if (dPw == 0) {
            TextView b = Ui.tv(this, "Cannot read display info (root needed).", 13, Ui.ACC, false);
            content.addView(b);
            return;
        }
        LinearLayout c = card("Resolution", null, false, null);
        c.addView(Ui.tv(this, dW + "×" + dH, 26, Ui.TXT, true));
        c.addView(Ui.tv(this, "Native " + dPw + "×" + dPh, 12, Ui.MUT, false));
        sub(c, "Presets");
        LinearLayout r = Ui.box(this, false);
        for (int p : new int[]{100, 90, 80, 70, 60}) {
            final int w = Math.round(dPw * p / 100f / 2f) * 2, h = Math.round(dPh * p / 100f / 2f) * 2;
            r.addView(Ui.chip(this, p + "%", w == dW && h == dH, () -> dispChange("wm size " + w + "x" + h)), Ui.weight(this, 2));
        }
        c.addView(r);
        sub(c, "Custom");
        LinearLayout two = Ui.box(this, false);
        final EditText ew = field("Width", String.valueOf(dW)), eh = field("Height", String.valueOf(dH));
        two.addView(ew, Ui.weight(this, 3));
        two.addView(eh, Ui.weight(this, 3));
        c.addView(two);
        LinearLayout a = Ui.box(this, false);
        a.setPadding(0, Ui.dp(this, 10), 0, 0);
        a.addView(Ui.chip(this, "Reset", false, () -> dispChange("wm size reset")), Ui.weight(this, 3));
        a.addView(Ui.chip(this, "Apply", true, () -> {
            int w = num(ew), h = num(eh);
            if (!(w >= 320 && w <= dPw * 1.5 && h >= 480 && h <= dPh * 1.5)) { toast("Invalid size"); return; }
            dispChange("wm size " + w + "x" + h);
        }), Ui.weight(this, 3));
        c.addView(a);

        c = card("Density · DPI", null, false, null);
        c.addView(Ui.tv(this, String.valueOf(dD), 26, Ui.TXT, true));
        c.addView(Ui.tv(this, "Native " + dPd, 12, Ui.MUT, false));
        sub(c, "Presets");
        Set<Integer> ds = new java.util.TreeSet<>(Arrays.asList(dPd, 320, 360, 400, 440, 480, 520));
        LinearLayout dr = Ui.box(this, false);
        int k = 0;
        for (final int v : ds) {
            if (v == 0) continue;
            if (k > 0 && k % 4 == 0) { c.addView(dr); dr = Ui.box(this, false); dr.setPadding(0, Ui.dp(this, 6), 0, 0); }
            dr.addView(Ui.chip(this, String.valueOf(v), v == dD, () -> dispChange("wm density " + v)), Ui.weight(this, 2));
            k++;
        }
        c.addView(dr);
        sub(c, "Custom");
        final EditText ed = field("DPI", String.valueOf(dD));
        c.addView(ed);
        LinearLayout a2 = Ui.box(this, false);
        a2.setPadding(0, Ui.dp(this, 10), 0, 0);
        a2.addView(Ui.chip(this, "Reset", false, () -> dispChange("wm density reset")), Ui.weight(this, 3));
        a2.addView(Ui.chip(this, "Apply", true, () -> {
            int d = num(ed);
            if (!(d >= 120 && d <= 800)) { toast("DPI must be 120–800"); return; }
            dispChange("wm density " + d);
        }), Ui.weight(this, 3));
        c.addView(a2);
        TextView n = Ui.tv(this, "Changes revert automatically after 20 s unless you tap Keep.", 12, Ui.MUT, false);
        n.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, 0);
        content.addView(n);
    }

    private EditText field(String hint, String val) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextColor(Ui.TXT);
        e.setHintTextColor(Ui.MUT);
        e.setSingleLine(true);
        e.setBackground(Ui.rr(this, Ui.CARD2, 14, Ui.LINE));
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        return e;
    }

    private static int num(EditText e) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return -1; } }

    private void dispChange(String cmd) {
        final String revert = (dOw.isEmpty() ? "wm size reset" : "wm size " + dOw) + "; " + (dOd.isEmpty() ? "wm density reset" : "wm density " + dOd);
        final String c = "D=" + DIRSH + "; mkdir -p \"$D\"; T=$(date +%s%N); rm -f \"$D/disp_keep\"; echo $T > \"$D/disp_tok\"; printf '%s\\n' '" + revert + "' > \"$D/disp_revert.sh\"; (sleep 20; [ \"$(cat \"$D/disp_tok\" 2>/dev/null)\" = \"$T\" ] && [ ! -f \"$D/disp_keep\" ] && sh \"$D/disp_revert.sh\") >/dev/null 2>&1 & " + cmd;
        showCountdown();
        bg(() -> { Sh.run(c); try { Thread.sleep(300); } catch (Exception ignored) { } return Sh.run("wm size; wm density"); }, t -> {
            loadDispFrom(t);
            render();
            if (cdMsg != null) cdMsg.setText(dW + "×" + dH + " · " + dD + " dpi");
        });
    }

    private void loadDispFrom(String t) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Override size: (\\d+)x(\\d+)").matcher(t);
        if (m.find()) { dOw = m.group(1) + "x" + m.group(2); dW = Integer.parseInt(m.group(1)); dH = Integer.parseInt(m.group(2)); } else { dOw = ""; dW = dPw; dH = dPh; }
        m = java.util.regex.Pattern.compile("Override density: (\\d+)").matcher(t);
        if (m.find()) { dOd = m.group(1); dD = Integer.parseInt(dOd); } else { dOd = ""; dD = dPd; }
    }

    private void showCountdown() {
        if (countdown != null) countdown.dismiss();
        final Dialog d = sheetDialog("Keep these settings?", "Applying…");
        d.setCancelable(false);
        countdown = d;
        cdMsg = (TextView) sheetBody(d).getChildAt(1);
        final TextView left = Ui.tv(this, "Reverting in 20 s", 13, Ui.ACC, true);
        LinearLayout b = sheetBody(d);
        b.addView(left);
        LinearLayout a = Ui.box(this, false);
        a.setPadding(0, Ui.dp(this, 10), 0, 0);
        final int[] n = {20};
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (!d.isShowing()) return;
            n[0]--;
            if (n[0] <= 0) { d.dismiss(); ui.postDelayed(this::loadDisp, 6000); return; }
            left.setText("Reverting in " + n[0] + " s");
            ui.postDelayed(tick[0], 1000);
        };
        a.addView(Ui.chip(this, "Revert", false, () -> {
            d.dismiss();
            bg(() -> { Sh.run("D=" + DIRSH + "; sh \"$D/disp_revert.sh\"; : > \"$D/disp_keep\""); try { Thread.sleep(600); } catch (Exception ignored) { } return Sh.run("wm size; wm density"); }, t -> { loadDispFrom(t); render(); });
        }), Ui.weight(this, 4));
        a.addView(Ui.chip(this, "Keep", true, () -> {
            d.dismiss();
            bg(() -> Sh.run("D=" + DIRSH + "; mkdir -p \"$D\"; : > \"$D/disp_keep\""), null);
            toast("Kept");
        }), Ui.weight(this, 4));
        b.addView(a);
        d.show();
        ui.postDelayed(tick[0], 1000);
    }

    // ---- More ----------------------------------------------------------------------------
    private void buildMore() {
        final String ver = g("hw.ver", "");
        LinearLayout c = card("Helper module", null, false, null);
        c.addView(rowText("Fox Tuner Helper " + ver, ver.isEmpty() ? "Not detected" : "Connected · applies your settings at boot", null, null));
        c.addView(rowSwitch("PowerHAL powerhint", ovl(), on("opt.bundle", true), v -> { optSet("bundle", v); toast("Reboot to apply"); }));
        c.addView(rowSwitch("Take over from ROM", "Stops ulquiorrad so it can't overwrite values", on("opt.takeover", true), v -> optSet("takeover", v)));
        c.addView(rowSwitch("Keep enforcing", "Re-applies if the ROM changes values (native foxd, 5 s check)", on("opt.watch", false), v -> optSet("watch", v)));

        c = card("Backup", null, false, null);
        c.addView(Ui.tv(this, bkText, 12, Ui.MUT, false));
        LinearLayout a = Ui.box(this, false);
        a.setPadding(0, Ui.dp(this, 10), 0, 0);
        a.addView(Ui.chip(this, "Back up", false, () -> {
            flushNow();
            bg(() -> Sh.ctl("backup") + "\n#" + Sh.ctl("backup-info"), r -> {
                toast(r.contains("ok") ? "Backup saved" : "Backup failed");
                reload(false);
            });
        }), Ui.weight(this, 3));
        a.addView(Ui.chip(this, "Restore", false, () -> {
            if (!bkOk) { toast("No backup found"); return; }
            confirm("Restore backup?", bkText + "\nReplaces all current profile settings.", "Restore", () -> {
                pend.clear();
                bg(() -> Sh.ctl("restore"), r -> { if (r.contains("ok")) { reload(false); toast("Settings restored"); } else toast("Restore failed"); });
            });
        }), Ui.weight(this, 3));
        c.addView(a);
        c.addView(rowSwitch("Auto backup", bkPath.isEmpty() ? "/sdcard/ProfilesTuner" : bkPath, on("opt.autobackup", true), v -> optSet("autobackup", v)));

        c = card("Quick Settings tile", null, false, null);
        final List<String> tm = new ArrayList<>(Arrays.asList(FoxTunerTileService.getCsv(this).split(",")));
        tm.remove("");
        LinearLayout tr = Ui.box(this, false);
        for (final String[] m : MODES) {
            boolean has = tm.contains(m[0]);
            tr.addView(Ui.chip(this, m[1].length() > 6 ? m[1].substring(0, 4) + "." : m[1], has, () -> {
                List<String> n = new ArrayList<>();
                for (String[] x : MODES) if (x[0].equals(m[0]) ? !tm.contains(x[0]) : tm.contains(x[0])) n.add(x[0]);
                if (n.isEmpty()) { toast("Keep at least one mode"); return; }
                FoxTunerTileService.saveCsv(this, String.join(",", n));
                render();
            }), Ui.weight(this, 2));
        }
        c.addView(tr);
        TextView hint = Ui.tv(this, "One tile cycles through the selected modes. Add “Fox Tuner” from the Quick Settings edit menu.", 12, Ui.MUT, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        c.addView(hint);

        c = card("Reset", null, false, null);
        c.addView(rowText("Reset this mode", null, null, () -> confirm("Reset " + MODES[modeIdx()][1] + "?", "Restore default values for this mode.", "Reset", () -> {
            final String m = mode();
            bg(() -> Sh.ctl("reset", m), r -> reload(false));
            toast("Mode reset");
        })));
        c.addView(rowText("Reset all profiles", null, null, () -> confirm("Reset all profiles?", "Restore default values for all modes.", "Reset all", () -> {
            bg(() -> Sh.ctl("resetall"), r -> reload(false));
            toast("All reset");
        })));

        c = card("System", null, false, null);
        List<String> R = roles();
        boolean prio = true, gov = false;
        for (String r : R) { if (!g("hw." + r + ".corectl", "1").equals("1")) prio = false; if (g("hw." + r + ".walt", "0").equals("1")) gov = true; }
        LinearLayout tags = Ui.box(this, true);
        tags.addView(tags("CPU caps", true, "Priority", prio, "Governor", gov));
        tags.addView(tags("GPU", !g("hw.gpu.ok", "1").equals("0"), "Cpuset", g("hw.cs", "0").equals("1"), "Thermal", g("hw.sconfig", "0").equals("1")));
        tags.addView(tags("Touch", g("hw.touch", "0").equals("1"), "Scheduler", g("hw.sched", "0").equals("1"), "Ulquiorrad", g("hw.ulq", "0").equals("1")));
        c.addView(tags);
        TextView dev = Ui.tv(this, g("hw.model", "") + " " + g("hw.device", ""), 12, Ui.MUT, false);
        dev.setPadding(0, Ui.dp(this, 8), 0, 0);
        c.addView(dev);
    }

    private View tags(Object... a) {
        LinearLayout r = Ui.box(this, false);
        r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        for (int i = 0; i + 1 < a.length; i += 2) {
            boolean ok = (Boolean) a[i + 1];
            TextView t = Ui.tv(this, (ok ? "✓ " : "✕ ") + a[i], 12, ok ? Ui.OK : Ui.BAD, true);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return r;
    }

    private void optSet(final String k, boolean v) {
        final String nv = v ? "1" : "0";
        S.put("opt." + k, nv);
        bg(() -> Sh.ctl("opt", k, nv), null);
    }

    private String ovl() {
        String t = g("hw.bundle", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("ok=(\\d+) bad=(\\d+) skip=(\\d+)").matcher(t);
        if (!m.find()) return t.isEmpty() ? "Systemless · reboot to apply" : t;
        return (Integer.parseInt(m.group(1)) > 0 ? "powerhint.json active" : "not active")
            + (Integer.parseInt(m.group(2)) > 0 ? " · mount failed" : "")
            + (Integer.parseInt(m.group(3)) > 0 ? " · file missing on this ROM" : "");
    }
}
