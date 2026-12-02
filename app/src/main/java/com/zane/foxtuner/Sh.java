package com.zane.foxtuner;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Runs a command through su and returns stdout. Always call from a background thread. */
final class Sh {
    static final String CTL = "sh /data/adb/modules/profiles_tuner/bin/ptctl.sh";

    private Sh() { }

    static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    private static Process proc;
    private static java.io.BufferedReader rd;
    private static java.io.OutputStream wr;
    private static final String END = "@@FOX_END@@";

    private static void open() throws Exception {
        close();
        proc = new ProcessBuilder("su").redirectErrorStream(false).start();
        final InputStream es = proc.getErrorStream();
        Thread t = new Thread(() -> { try { drain(es); } catch (Exception ignored) { } });
        t.setDaemon(true);
        t.start();
        rd = new java.io.BufferedReader(new java.io.InputStreamReader(proc.getInputStream(), "UTF-8"));
        wr = proc.getOutputStream();
    }

    private static void close() {
        try { if (proc != null) proc.destroy(); } catch (Exception ignored) { }
        proc = null; rd = null; wr = null;
    }

    /** One long-lived root shell: no su start-up cost per command. */
    static synchronized String run(String cmd) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (proc == null) open();
                wr.write(("{ " + cmd + "\n} </dev/null 2>/dev/null; echo; echo " + END + "\n").getBytes("UTF-8"));
                wr.flush();
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = rd.readLine()) != null) {
                    if (line.equals(END)) {
                        String o = sb.toString();
                        if (o.endsWith("\n")) o = o.substring(0, o.length() - 1);
                        return o;
                    }
                    sb.append(line).append('\n');
                }
                close();
            } catch (Exception e) {
                close();
            }
        }
        return "";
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
