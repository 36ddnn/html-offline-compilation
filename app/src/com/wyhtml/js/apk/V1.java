package com.wyhtml.js.apk;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * APK v1（JAR）签名：生成 MANIFEST.MF、CERT.SF、CERT.RSA。
 * 只依赖 java.util.zip 与 java.security，可脱离安卓运行。
 */
final class V1 {

    private V1() {
    }

    static class Item {
        String name;
        byte[] data;
        int method;
        long time;
        boolean dir;
    }

    static void sign(File in, File out, Signer.Identity id) throws Exception {
        List<Item> items = new ArrayList<>();
        ZipFile zip = new ZipFile(in);
        try {
            Enumeration<? extends ZipEntry> es = zip.entries();
            while (es.hasMoreElements()) {
                ZipEntry e = es.nextElement();
                if (e.isDirectory()) continue;
                String n = e.getName();
                if (n.startsWith("META-INF/")) continue; // 旧签名一律丢弃
                Item it = new Item();
                it.name = n;
                it.method = e.getMethod();
                it.time = e.getTime() > 0 ? e.getTime() : System.currentTimeMillis();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                java.io.InputStream is = zip.getInputStream(e);
                byte[] buf = new byte[16384];
                int len;
                while ((len = is.read(buf)) > 0) bo.write(buf, 0, len);
                is.close();
                it.data = bo.toByteArray();
                items.add(it);
            }
        } finally {
            zip.close();
        }

        // 1. MANIFEST.MF
        StringBuilder mf = new StringBuilder();
        mf.append("Manifest-Version: 1.0\r\n");
        mf.append("Created-By: 1.0 (HTML离线编译)\r\n\r\n");
        Map<String, String> sections = new LinkedHashMap<>();
        for (Item it : items) {
            StringBuilder sec = new StringBuilder();
            sec.append("Name: ").append(it.name).append("\r\n");
            sec.append("SHA-256-Digest: ").append(Signer.b64(Signer.sha256(it.data))).append("\r\n\r\n");
            sections.put(it.name, sec.toString());
            mf.append(sec);
        }
        byte[] mfBytes = Der.utf8Bytes(mf.toString());

        // 2. CERT.SF
        StringBuilder sf = new StringBuilder();
        sf.append("Signature-Version: 1.0\r\n");
        sf.append("Created-By: 1.0 (HTML离线编译)\r\n");
        sf.append("SHA-256-Digest-Manifest: ").append(Signer.b64(Signer.sha256(mfBytes))).append("\r\n\r\n");
        for (Map.Entry<String, String> en : sections.entrySet()) {
            byte[] secBytes = Der.utf8Bytes(en.getValue());
            sf.append("Name: ").append(en.getKey()).append("\r\n");
            sf.append("SHA-256-Digest: ").append(Signer.b64(Signer.sha256(secBytes))).append("\r\n\r\n");
        }
        byte[] sfBytes = Der.utf8Bytes(sf.toString());

        // 3. CERT.RSA
        byte[] p7 = Signer.signPkcs7(sfBytes, id);

        // 4. 重新打包
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
        zos.setLevel(9);
        try {
            List<Item> all = new ArrayList<>();
            all.add(meta("META-INF/MANIFEST.MF", mfBytes));
            all.add(meta("META-INF/CERT.SF", sfBytes));
            all.add(meta("META-INF/CERT.RSA", p7));
            all.addAll(items);
            for (Item it : all) {
                ZipEntry e = new ZipEntry(it.name);
                e.setTime(it.time);
                if (it.method == ZipEntry.STORED) {
                    e.setMethod(ZipEntry.STORED);
                    CRC32 crc = new CRC32();
                    crc.update(it.data);
                    e.setCrc(crc.getValue());
                    e.setSize(it.data.length);
                    e.setCompressedSize(it.data.length);
                } else {
                    e.setMethod(ZipEntry.DEFLATED);
                }
                zos.putNextEntry(e);
                zos.write(it.data);
                zos.closeEntry();
            }
        } finally {
            zos.close();
        }
    }

    private static Item meta(String name, byte[] data) {
        Item it = new Item();
        it.name = name;
        it.data = data;
        it.method = ZipEntry.DEFLATED;
        it.time = System.currentTimeMillis();
        return it;
    }
}