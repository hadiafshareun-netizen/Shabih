package com.example.generated;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/** در manifest یک همزاد می‌گردد که کدام صفحه، لینک https یک دامنه را می‌گیرد. */
final class LinkFinder {

    private LinkFinder() { }

    /** نام صفحهٔ مناسب، یا null اگر پیدا نشد. */
    static String findViewActivity(String apkPath, String host) {
        if (host == null) return null;
        try {
            return find(readManifest(apkPath), host);
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] readManifest(String apk) throws IOException {
        ZipFile z = new ZipFile(apk);
        try {
            InputStream is = z.getInputStream(z.getEntry("AndroidManifest.xml"));
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            is.close();
            return bo.toByteArray();
        } finally {
            z.close();
        }
    }

    private static String find(byte[] in, String host) {
        ByteBuffer b = ByteBuffer.wrap(in).order(ByteOrder.LITTLE_ENDIAN);
        int ps = b.getShort(2) & 0xFFFF;
        int poolSize = b.getInt(ps + 4);
        int count = b.getInt(ps + 8);
        boolean utf8 = (b.getInt(ps + 16) & 0x100) != 0;
        int strStart = b.getInt(ps + 20);

        List<String> strs = new ArrayList<String>();
        for (int i = 0; i < count; i++) {
            int off = ps + strStart + b.getInt(ps + 28 + 4 * i);
            strs.add(utf8 ? ManifestPatcher.readUtf8(in, off) : ManifestPatcher.readUtf16(b, off));
        }

        String curActivity = null;
        boolean inFilter = false;
        boolean isView = false;
        List<String> schemes = new ArrayList<String>();
        List<String> hosts = new ArrayList<String>();

        int pos = ps + poolSize;
        while (pos + 8 <= in.length) {
            int type = b.getShort(pos) & 0xFFFF;
            int size = b.getInt(pos + 4);
            if (size <= 0) break;
            if (type == 0x0102 || type == 0x0103) {
                String el = strs.get(b.getInt(pos + 20));
                if (type == 0x0102) {
                    if (el.equals("activity") || el.equals("activity-alias")) {
                        curActivity = attr(b, pos, strs, "name");
                    } else if (el.equals("intent-filter")) {
                        inFilter = true;
                        isView = false;
                        schemes.clear();
                        hosts.clear();
                    } else if (inFilter && el.equals("action")) {
                        if ("android.intent.action.VIEW".equals(attr(b, pos, strs, "name"))) isView = true;
                    } else if (inFilter && el.equals("data")) {
                        String sc = attr(b, pos, strs, "scheme");
                        if (sc != null) schemes.add(sc);
                        String h = attr(b, pos, strs, "host");
                        if (h != null) hosts.add(h);
                    }
                } else {
                    if (el.equals("intent-filter")) {
                        if (inFilter && isView && curActivity != null
                                && (schemes.contains("https") || schemes.contains("http"))
                                && hostMatches(hosts, host)) {
                            return curActivity;
                        }
                        inFilter = false;
                    } else if (el.equals("activity") || el.equals("activity-alias")) {
                        curActivity = null;
                    }
                }
            }
            pos += size;
        }
        return null;
    }

    private static boolean hostMatches(List<String> hosts, String host) {
        for (String h : hosts) {
            if (h.equals(host)) return true;
            if (h.startsWith("*.") && host.endsWith(h.substring(1))) return true;
        }
        return false;
    }

    private static String attr(ByteBuffer b, int pos, List<String> strs, String want) {
        int aStart = pos + 16 + (b.getShort(pos + 24) & 0xFFFF);
        int aSize = b.getShort(pos + 26) & 0xFFFF;
        int aCount = b.getShort(pos + 28) & 0xFFFF;
        for (int k = 0; k < aCount; k++) {
            int a = aStart + k * aSize;
            if (!strs.get(b.getInt(a + 4)).equals(want)) continue;
            if ((b.get(a + 15) & 0xFF) == 3) return strs.get(b.getInt(a + 16));
            int raw = b.getInt(a + 8);
            if (raw >= 0 && raw < strs.size()) return strs.get(raw);
            return null;
        }
        return null;
    }
}
