package com.example.generated;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** ویرایش AndroidManifest.xml باینری: عوض کردن نام بسته و نام‌های وابسته به آن. */
final class ManifestPatcher {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Set<String> COMPONENTS = new HashSet<String>(Arrays.asList(
            "application", "activity", "activity-alias", "service", "receiver", "provider"));
    private static final Set<String> PERM_ELEMENTS = new HashSet<String>(Arrays.asList(
            "permission", "uses-permission", "uses-permission-sdk-23", "permission-group", "permission-tree"));

    private final String oldPkg;
    private final String newPkg;
    private final String tag;
    private final String label;
    private int pendingLabelAttr = -1;

    private ManifestPatcher(String oldPkg, String newPkg, String tag, String label) {
        this.oldPkg = oldPkg;
        this.newPkg = newPkg;
        this.tag = tag;
        this.label = label;
    }

    static byte[] patch(byte[] in, String oldPkg, String newPkg, String tag, String label) throws IOException {
        return new ManifestPatcher(oldPkg, newPkg, tag, label).run(in);
    }

    private byte[] run(byte[] in) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(in).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getShort(0) != 0x0003) throw new IOException("manifest باینری نیست");
        int ps = b.getShort(2) & 0xFFFF;
        if (b.getShort(ps) != 0x0001) throw new IOException("string pool پیدا نشد");
        int poolSize = b.getInt(ps + 4);
        int count = b.getInt(ps + 8);
        int styles = b.getInt(ps + 12);
        boolean utf8 = (b.getInt(ps + 16) & 0x100) != 0;
        int strStart = b.getInt(ps + 20);
        if (styles != 0) throw new IOException("string pool دارای style است");

        List<String> strs = new ArrayList<String>();
        for (int i = 0; i < count; i++) {
            int off = ps + strStart + b.getInt(ps + 28 + 4 * i);
            strs.add(utf8 ? readUtf8(in, off) : readUtf16(b, off));
        }

        byte[] rest = Arrays.copyOfRange(in, ps + poolSize, in.length);
        ByteBuffer r = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 0;
        while (pos + 8 <= rest.length) {
            int type = r.getShort(pos) & 0xFFFF;
            int size = r.getInt(pos + 4);
            if (size <= 0) break;
            if (type == 0x0102) patchElement(r, pos, strs);
            pos += size;
        }

        byte[] pool = encodePool(strs, utf8);
        ByteBuffer out = ByteBuffer.allocate(ps + pool.length + rest.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put(in, 0, ps);
        out.put(pool);
        out.put(rest);
        out.putInt(4, out.capacity());
        return out.array();
    }

    private void patchElement(ByteBuffer r, int pos, List<String> strs) {
        String el = strs.get(r.getInt(pos + 20));
        int aStart = pos + 16 + (r.getShort(pos + 24) & 0xFFFF);
        int aSize = r.getShort(pos + 26) & 0xFFFF;
        int aCount = r.getShort(pos + 28) & 0xFFFF;
        int labelAttr = -1;
        String nameVal = null;
        for (int k = 0; k < aCount; k++) {
            int a = aStart + k * aSize;
            String attr = strs.get(r.getInt(a + 4));
            if (label != null && attr.equals("label")) {
                if (el.equals("application")) {
                    setString(r, a, strs, label);
                    continue;
                }
                if (el.equals("activity") || el.equals("activity-alias")) labelAttr = a;
            }
            if ((r.get(a + 15) & 0xFF) != 3) continue; // فقط مقدارهای رشته‌ای
            String v = strs.get(r.getInt(a + 16));
            if (el.equals("category") && attr.equals("name")) nameVal = v;
            String nv = rewrite(el, attr, v);
            if (nv != null && !nv.equals(v)) setString(r, a, strs, nv);
        }
        if (el.equals("activity") || el.equals("activity-alias")) {
            pendingLabelAttr = labelAttr;
        } else if (el.equals("service") || el.equals("receiver") || el.equals("provider")) {
            pendingLabelAttr = -1;
        } else if (label != null && el.equals("category") && pendingLabelAttr >= 0
                && "android.intent.category.LAUNCHER".equals(nameVal)) {
            setString(r, pendingLabelAttr, strs, label); // نام صفحهٔ اصلی (لانچر) هم عوض شود
            pendingLabelAttr = -1;
        }
    }

    private static void setString(ByteBuffer r, int a, List<String> strs, String value) {
        strs.add(value);
        int ni = strs.size() - 1;
        r.putInt(a + 8, ni);
        r.putShort(a + 12, (short) 8);
        r.put(a + 14, (byte) 0);
        r.put(a + 15, (byte) 3);
        r.putInt(a + 16, ni);
    }

    private String rewrite(String el, String at, String v) {
        if (el.equals("manifest") && at.equals("package")) return newPkg;
        if (COMPONENTS.contains(el) && (at.equals("name") || at.equals("targetActivity")
                || at.equals("backupAgent") || at.equals("manageSpaceActivity"))) {
            if (v.startsWith(".")) return oldPkg + v;
            if (v.indexOf('.') < 0) return oldPkg + "." + v;
            return v;
        }
        if (el.equals("provider") && at.equals("authorities")) {
            StringBuilder sb = new StringBuilder();
            for (String part : v.split(";")) {
                if (sb.length() > 0) sb.append(';');
                sb.append(part).append('.').append(tag);
            }
            return sb.toString();
        }
        if (at.equals("permission") || (PERM_ELEMENTS.contains(el) && at.equals("name"))) {
            if (v.startsWith(oldPkg + ".")) return newPkg + v.substring(oldPkg.length());
        }
        return null;
    }

    // ---------- string pool ----------

    private static String readUtf8(byte[] d, int off) {
        int[] p = {off};
        readLen8(d, p);
        int n = readLen8(d, p);
        return new String(d, p[0], n, UTF8);
    }

    private static int readLen8(byte[] d, int[] p) {
        int v = d[p[0]++] & 0xFF;
        if ((v & 0x80) != 0) v = ((v & 0x7F) << 8) | (d[p[0]++] & 0xFF);
        return v;
    }

    private static String readUtf16(ByteBuffer b, int off) {
        int len = b.getShort(off) & 0xFFFF;
        off += 2;
        if ((len & 0x8000) != 0) {
            len = ((len & 0x7FFF) << 16) | (b.getShort(off) & 0xFFFF);
            off += 2;
        }
        char[] c = new char[len];
        for (int i = 0; i < len; i++) c[i] = b.getChar(off + 2 * i);
        return new String(c);
    }

    private static byte[] encodePool(List<String> strs, boolean utf8) {
        int n = strs.size();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offs = new int[n];
        for (int i = 0; i < n; i++) {
            offs[i] = data.size();
            String s = strs.get(i);
            if (utf8) {
                byte[] u = s.getBytes(UTF8);
                writeLen8(data, s.length());
                writeLen8(data, u.length);
                data.write(u, 0, u.length);
                data.write(0);
            } else {
                int len = s.length();
                if (len > 0x7FFF) {
                    int hi = (len >> 16) | 0x8000;
                    data.write(hi & 0xFF);
                    data.write((hi >> 8) & 0xFF);
                    data.write(len & 0xFF);
                    data.write((len >> 8) & 0xFF);
                } else {
                    data.write(len & 0xFF);
                    data.write((len >> 8) & 0xFF);
                }
                for (int k = 0; k < len; k++) {
                    char c = s.charAt(k);
                    data.write(c & 0xFF);
                    data.write((c >> 8) & 0xFF);
                }
                data.write(0);
                data.write(0);
            }
        }
        while (data.size() % 4 != 0) data.write(0);

        int strStart = 28 + 4 * n;
        int size = strStart + data.size();
        ByteBuffer o = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        o.putShort((short) 1);
        o.putShort((short) 28);
        o.putInt(size);
        o.putInt(n);
        o.putInt(0);
        o.putInt(utf8 ? 0x100 : 0);
        o.putInt(strStart);
        o.putInt(0);
        for (int i = 0; i < n; i++) o.putInt(offs[i]);
        o.put(data.toByteArray());
        return o.array();
    }

    private static void writeLen8(ByteArrayOutputStream o, int v) {
        if (v > 0x7F) {
            o.write((v >> 8) | 0x80);
            o.write(v & 0xFF);
        } else {
            o.write(v);
        }
    }
}
