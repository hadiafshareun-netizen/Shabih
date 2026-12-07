package com.example.generated;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import com.android.apksig.ApkSigner;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** ساخت همزاد: کپی APK ← تغییر نام بسته ← امضای دوباره. */
final class Cloner {

    private Cloner() { }

    /** برای هر بخش APK برنامه (اصلی + بخش‌های Split) یک فایل امضاشده با نام بستهٔ جدید می‌سازد. */
    static List<File> build(Context ctx, String pkg, String tag, String label) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
        String newPkg = pkg + "." + tag;

        List<String> sources = new ArrayList<String>();
        sources.add(ai.sourceDir);
        if (ai.splitSourceDirs != null) sources.addAll(Arrays.asList(ai.splitSourceDirs));

        File dir = new File(ctx.getCacheDir(), "clones");
        dir.mkdirs();
        File[] old = dir.listFiles(); // پاک‌سازی فایل‌های موقت قبلی
        if (old != null) for (File f : old) f.delete();
        List<File> result = new ArrayList<File>();
        for (int i = 0; i < sources.size(); i++) {
            File src = new File(sources.get(i));
            byte[] manifest;
            ZipFile z = new ZipFile(src);
            try {
                manifest = readAll(z.getInputStream(z.getEntry("AndroidManifest.xml")));
            } finally {
                z.close();
            }
            byte[] patched = ManifestPatcher.patch(manifest, pkg, newPkg, tag, label);
            File unsigned = new File(dir, newPkg + "-" + i + "-unsigned.apk");
            File signed = new File(dir, newPkg + "-" + i + ".apk");
            rewriteZip(src, unsigned, patched);
            sign(ctx, unsigned, signed);
            unsigned.delete();
            result.add(signed);
        }
        return result;
    }

    // ---------- zip ----------

    private static final class CountOut extends FilterOutputStream {
        long count;
        CountOut(OutputStream o) { super(o); }
        @Override public void write(int b) throws IOException { out.write(b); count++; }
        @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); count += len; }
    }

    private static boolean isSignatureFile(String n) {
        return n.equals("META-INF/MANIFEST.MF")
                || (n.startsWith("META-INF/") && n.indexOf('/', 9) < 0
                && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC")));
    }

    private static void rewriteZip(File src, File dst, byte[] manifest) throws IOException {
        CountOut co = new CountOut(new BufferedOutputStream(new FileOutputStream(dst)));
        ZipOutputStream zos = new ZipOutputStream(co);
        ZipFile zf = new ZipFile(src);
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory() || isSignatureFile(n)) continue;

                byte[] data = n.equals("AndroidManifest.xml") ? manifest : null;
                boolean stored = e.getMethod() == ZipEntry.STORED;
                if (stored && data == null) data = readAll(zf.getInputStream(e));
                ZipEntry ne = new ZipEntry(n);

                zos.closeEntry();
                if (stored) {
                    CRC32 crc = new CRC32();
                    crc.update(data, 0, data.length);
                    ne.setMethod(ZipEntry.STORED);
                    ne.setSize(data.length);
                    ne.setCompressedSize(data.length);
                    ne.setCrc(crc.getValue());
                    int align = n.endsWith(".so") ? 4096 : 4;
                    int base = 30 + n.getBytes("UTF-8").length;
                    int pad = (int) ((align - ((co.count + base) % align)) % align);
                    if (pad > 0) {
                        if (pad < 4) pad += align;
                        byte[] x = new byte[pad];
                        x[0] = (byte) 0x35;
                        x[1] = (byte) 0xD9;
                        x[2] = (byte) ((pad - 4) & 0xFF);
                        x[3] = (byte) (((pad - 4) >> 8) & 0xFF);
                        ne.setExtra(x);
                    }
                } else {
                    ne.setMethod(ZipEntry.DEFLATED);
                    if (data == null) data = readAll(zf.getInputStream(e));
                }
                zos.putNextEntry(ne);
                zos.write(data, 0, data.length);
            }
            zos.closeEntry();
        } finally {
            zf.close();
            zos.close();
        }
    }

    // ---------- signing ----------

    private static void sign(Context ctx, File in, File out) throws Exception {
        File kf = new File(ctx.getFilesDir(), "clone.key");
        File cf = new File(ctx.getFilesDir(), "clone.crt");
        PrivateKey key;
        X509Certificate cert;
        if (kf.exists() && cf.exists()) {
            key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(readAll(new FileInputStream(kf))));
            cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(readAll(new FileInputStream(cf))));
        } else {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair kp = g.generateKeyPair();
            X500Name name = new X500Name("CN=Shabih Cloner");
            Date from = new Date(System.currentTimeMillis() - 86400000L);
            Date to = new Date(from.getTime() + 9000L * 86400000L);
            JcaX509v3CertificateBuilder cb = new JcaX509v3CertificateBuilder(
                    name, BigInteger.valueOf(System.currentTimeMillis()), from, to, name, kp.getPublic());
            ContentSigner cs = new JcaContentSignerBuilder("SHA256withRSA").build(kp.getPrivate());
            cert = new JcaX509CertificateConverter().getCertificate(cb.build(cs));
            key = kp.getPrivate();
            writeAll(kf, key.getEncoded());
            writeAll(cf, cert.getEncoded());
        }

        ApkSigner.SignerConfig sc = new ApkSigner.SignerConfig.Builder(
                "cloner", key, Collections.singletonList(cert)).build();
        ApkSigner.Builder b = new ApkSigner.Builder(Collections.singletonList(sc))
                .setInputApk(in)
                .setOutputApk(out)
                .setMinSdkVersion(26)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false);
        try { // حفظ هم‌ترازی (zipalign)؛ اگر در این نسخه نبود، نادیده گرفته می‌شود
            ApkSigner.Builder.class.getMethod("setAlignmentPreserved", boolean.class).invoke(b, true);
        } catch (Exception ignored) { }
        b.build().sign();
    }

    // ---------- io ----------

    private static byte[] readAll(InputStream is) throws IOException {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            is.close();
        }
    }

    private static void writeAll(File f, byte[] d) throws IOException {
        FileOutputStream fo = new FileOutputStream(f);
        try { fo.write(d); } finally { fo.close(); }
    }
}
