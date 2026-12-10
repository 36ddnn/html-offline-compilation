package com.wyhtml.js.apk;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 把网页项目打进模板 APK，改清单、换图标、写资源字符串，最后做 v1 签名。
 * 纯 Java 实现（不引用 android.*），电脑上可直接跑验证。
 */
public final class Builder {

    public interface Progress {
        void on(int percent, String label);
    }

    public static class Spec {
        public String pkg;
        public String appName;
        public String versionName;
        public int versionCode;
        public String developer;
        public Set<String> permissions;
    }

    private Builder() {
    }

    /** 模板里可以替换的图标条目：各密度目录下的 ic_launcher.png */
    public static List<String> iconEntries(byte[] template) throws Exception {
        List<String> out = new ArrayList<>();
        ZipFile zf = openTemp(template);
        try {
            java.util.Enumeration<? extends ZipEntry> es = zf.entries();
            while (es.hasMoreElements()) {
                ZipEntry e = es.nextElement();
                String n = e.getName().replace('\\', '/');
                if (n.startsWith("res/") && n.contains("ic_launcher") && n.endsWith(".png")) {
                    out.add(n);
                }
            }
        } finally {
            zf.close();
        }
        return out;
    }

    /**
     * @param template 模板 APK（未签名）
     * @param webFiles 相对路径 -> 内容，全部放进 assets/www
     * @param icons    条目名 -> PNG 字节，为空则用模板自带的安卓图标
     */
    public static byte[] build(byte[] template, Map<String, byte[]> webFiles,
                               Map<String, byte[]> icons, Spec spec, Progress p) throws Exception {
        report(p, 6, "读取模板");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        Map<String, Integer> methods = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        ZipFile zf = openTemp(template);
        try {
            java.util.Enumeration<? extends ZipEntry> es = zf.entries();
            while (es.hasMoreElements()) {
                ZipEntry e = es.nextElement();
                if (e.isDirectory()) continue;
                String n = e.getName().replace('\\', '/');
                if (n.startsWith("META-INF/")) continue;
                if (n.startsWith("assets/www/")) continue;
                byte[] data = readAll(zf.getInputStream(e));
                if (n.equals("AndroidManifest.xml")) {
                    report(p, 14, "改写清单");
                    data = patchManifest(data, spec);
                } else if (n.equals("resources.arsc")) {
                    report(p, 22, "替换应用名称");
                    data = patchArsc(data, spec.appName);
                } else if (icons != null && n.contains("ic_launcher") && n.endsWith(".png")) {
                    byte[] icon = icons.get(n);
                    if (icon == null) icon = pickAny(icons);
                    if (icon != null) data = icon;
                }
                entries.put(n, data);
                methods.put(n, e.getMethod());
                order.add(n);
            }
        } finally {
            zf.close();
        }

        report(p, 34, "写入网页文件");
        int i = 0;
        for (Map.Entry<String, byte[]> en : webFiles.entrySet()) {
            String name = "assets/www/" + en.getKey();
            entries.put(name, en.getValue());
            methods.put(name, ZipEntry.DEFLATED);
            order.add(name);
            if (++i % 8 == 0) report(p, 34 + Math.min(20, i / 4), "写入网页文件");
        }
        String info = "name=" + spec.appName + "\nversion=" + spec.versionName + " (" + spec.versionCode + ")\n"
                + "package=" + spec.pkg + "\ndeveloper=" + (spec.developer == null ? "" : spec.developer) + "\n";
        entries.put("assets/wy_info.txt", Der.utf8Bytes(info));
        methods.put("assets/wy_info.txt", ZipEntry.DEFLATED);
        order.add("assets/wy_info.txt");

        report(p, 60, "打包 APK");
        File tmpDir = new File(System.getProperty("java.io.tmpdir", "."));
        File raw = File.createTempFile("wy_raw", ".apk", tmpDir);
        File signed = File.createTempFile("wy_signed", ".apk", tmpDir);
        try {
            ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(raw));
            zos.setLevel(9);
            try {
                for (String n : order) {
                    byte[] data = entries.get(n);
                    ZipEntry e = new ZipEntry(n);
                    Integer m = methods.get(n);
                    if (m != null && m == ZipEntry.STORED) {
                        e.setMethod(ZipEntry.STORED);
                        CRC32 crc = new CRC32();
                        crc.update(data);
                        e.setCrc(crc.getValue());
                        e.setSize(data.length);
                        e.setCompressedSize(data.length);
                    } else {
                        e.setMethod(ZipEntry.DEFLATED);
                    }
                    e.setTime(System.currentTimeMillis());
                    zos.putNextEntry(e);
                    zos.write(data);
                    zos.closeEntry();
                }
            } finally {
                zos.close();
            }

            report(p, 74, "生成签名证书");
            Signer.Identity id = Signer.createFixedIdentity("wyhtml");
            report(p, 82, "签名 APK");
            V1.sign(raw, signed, id);
            report(p, 96, "完成");
            return readAll(new java.io.FileInputStream(signed));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            raw.delete();
            //noinspection ResultOfMethodCallIgnored
            signed.delete();
        }
    }

    private static byte[] pickAny(Map<String, byte[]> icons) {
        for (byte[] v : icons.values()) if (v != null) return v;
        return null;
    }

    private static byte[] patchManifest(byte[] xml, Spec spec) throws Exception {
        int poolOff = BinXml.findPool(xml, 8);
        if (poolOff < 0) throw new IllegalStateException("清单里找不到字符串池");
        String[] pool = BinXml.readStrings(xml, poolOff);

        String oldPkg = null;
        String oldVer = null;
        for (int off : BinXml.elementChunks(xml, poolOff)) {
            if (!"manifest".equals(BinXml.elementName(xml, off, pool))) continue;
            int start = BinXml.attrStart(xml, off);
            int count = BinXml.attrCount(xml, off);
            for (int a = 0; a < count; a++) {
                int attrOff = start + a * 20;
                String an = BinXml.attrName(xml, attrOff, pool);
                if ("package".equals(an)) oldPkg = BinXml.attrString(xml, attrOff, pool);
                if ("versionName".equals(an)) oldVer = BinXml.attrString(xml, attrOff, pool);
            }
        }

        if (oldPkg != null && spec.pkg != null && !spec.pkg.equals(oldPkg)) {
            xml = replaceInStrings(xml, poolOff, oldPkg, spec.pkg);
        }
        if (oldVer != null && spec.versionName != null && !spec.versionName.equals(oldVer)) {
            xml = replaceInStrings(xml, poolOff, oldVer, spec.versionName);
        }

        poolOff = BinXml.findPool(xml, 8);
        pool = BinXml.readStrings(xml, poolOff);

        for (int off : BinXml.elementChunks(xml, poolOff)) {
            String el = BinXml.elementName(xml, off, pool);
            int start = BinXml.attrStart(xml, off);
            int count = BinXml.attrCount(xml, off);
            if ("manifest".equals(el)) {
                for (int a = 0; a < count; a++) {
                    int attrOff = start + a * 20;
                    if ("versionCode".equals(BinXml.attrName(xml, attrOff, pool))) {
                        BinXml.setAttrData(xml, attrOff, spec.versionCode);
                    }
                }
            } else if ("uses-permission".equals(el)) {
                String name = null;
                int maxOff = -1;
                for (int a = 0; a < count; a++) {
                    int attrOff = start + a * 20;
                    String an = BinXml.attrName(xml, attrOff, pool);
                    if ("name".equals(an)) name = BinXml.attrString(xml, attrOff, pool);
                    if ("maxSdkVersion".equals(an)) maxOff = attrOff;
                }
                if (name != null && maxOff > 0) {
                    boolean on = spec.permissions != null && spec.permissions.contains(name);
                    BinXml.setAttrData(xml, maxOff, on ? 0x7FFFFFFF : 0);
                }
            }
        }
        return xml;
    }

    private static byte[] replaceInStrings(byte[] xml, int poolOff, String find, String repl) {
        String[] pool = BinXml.readStrings(xml, poolOff);
        boolean hit = false;
        for (int i = 0; i < pool.length; i++) {
            if (find.equals(pool[i])) {
                pool[i] = repl;
                hit = true;
            }
        }
        return hit ? BinXml.replacePool(xml, poolOff, pool) : xml;
    }

    private static byte[] patchArsc(byte[] arsc, String appName) throws Exception {
        int poolOff = BinXml.findPool(arsc, 12);
        if (poolOff < 0) throw new IllegalStateException("资源表里找不到字符串池");
        String[] pool = BinXml.readStrings(arsc, poolOff);
        int idx = -1;
        for (int i = 0; i < pool.length; i++) {
            if ("HTML应用".equals(pool[i])) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return arsc;
        pool[idx] = appName;
        return BinXml.replacePool(arsc, poolOff, pool);
    }

    private static ZipFile openTemp(byte[] data) throws Exception {
        File f = File.createTempFile("wy_tpl", ".apk",
                new File(System.getProperty("java.io.tmpdir", ".")));
        FileOutputStream os = new FileOutputStream(f);
        os.write(data);
        os.close();
        f.deleteOnExit();
        return new ZipFile(f);
    }

    private static byte[] readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        is.close();
        return bo.toByteArray();
    }

    private static void report(Progress p, int pct, String label) {
        if (p != null) p.on(pct, label);
    }
}