package com.zane.foxtuner;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Runs a command through su and returns stdout. Always call from a background thread. */
final class Sh {
    static final String CTL = "sh /data/adb/modules/profiles_tuner/bin/ptctl.sh";

    private Sh() { }

    static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static String run(String cmd) {
        try {
            Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(false).start();
            final InputStream es = p.getErrorStream();
            Thread t = new Thread(() -> { try { drain(es); } catch (Exception ignored) { } });
            t.start();
            String out = read(p.getInputStream());
            p.waitFor();
            t.join(1000);
            return out;
        } catch (Exception e) {
            return "";
        }
    }

    static String ctl(String... a) {
        StringBuilder sb = new StringBuilder(CTL);
        for (String x : a) sb.append(' ').append(q(x));
        return run(sb.toString());
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toString("UTF-8");
    }

    private static void drain(InputStream in) throws Exception {
        byte[] b = new byte[4096];
        while (in.read(b) > 0) { }
    }
}
