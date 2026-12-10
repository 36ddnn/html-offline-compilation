package com.wyhtml.js;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 把用户选的网页素材复制进项目目录，只接受网页用得到的文件类型 */
public class Importer {

    public interface Progress {
        void on(int percent, String label);
    }

    public static class Result {
        public int added;
        public List<String> rejected = new ArrayList<>();
        public String error;
    }

    private static final Set<String> OK = new HashSet<>(Arrays.asList(
            "html", "htm", "xhtml", "css", "js", "mjs", "json", "php", "txt", "xml", "svg",
            "png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "avif",
            "woff", "woff2", "ttf", "otf", "eot",
            "mp3", "mp4", "webm", "ogg", "wav", "m4a", "wasm", "map", "csv", "md"));

    public static boolean allowed(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = name.substring(dot + 1).toLowerCase();
        return OK.contains(ext);
    }

    public static String safeName(String name) {
        if (name == null) return "file";
        name = name.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replace("..", "");
        return name.isEmpty() ? "file" : name;
    }

    public static Result importZip(Context ctx, Uri uri, File www, Progress p) {
        Result r = new Result();
        try {
            InputStream is = ctx.getContentResolver().openInputStream(uri);
            ZipInputStream zis = new ZipInputStream(is);
            List<ZipEntry> entries = new ArrayList<>();
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                entries.add(e);
            }
            zis.close();

            String common = commonRoot(entries);
            is = ctx.getContentResolver().openInputStream(uri);
            zis = new ZipInputStream(is);
            int n = 0;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                if (common != null && name.startsWith(common)) name = name.substring(common.length());
                String base = safeName(name);
                String dirPart = name.contains("/") ? name.substring(0, name.lastIndexOf('/')) : "";
                if (!allowed(base)) {
                    r.rejected.add(base);
                    continue;
                }
                File out = new File(www, (dirPart.isEmpty() ? "" : dirPart + "/") + base);
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                FileOutputStream os = new FileOutputStream(out);
                byte[] buf = new byte[16384];
                int len;
                while ((len = zis.read(buf)) > 0) os.write(buf, 0, len);
                os.close();
                r.added++;
                if (p != null) p.on(Math.min(90, 10 + n++ % 80), "解压 " + base);
            }
            zis.close();
        } catch (Exception ex) {
            r.error = String.valueOf(ex.getMessage());
        }
        return r;
    }

    private static String commonRoot(List<ZipEntry> entries) {
        String common = null;
        for (ZipEntry e : entries) {
            String n = e.getName().replace('\\', '/');
            int slash = n.indexOf('/');
            if (slash < 0) return null;
            String top = n.substring(0, slash + 1);
            if (common == null) common = top;
            else if (!common.equals(top)) return null;
        }
        return common;
    }

    public static Result importSingle(Context ctx, Uri uri, File www, Progress p) {
        Result r = new Result();
        try {
            String name = queryName(ctx, uri);
            if (name == null) name = "file";
            if (!allowed(name)) {
                r.rejected.add(name);
                return r;
            }
            InputStream is = ctx.getContentResolver().openInputStream(uri);
            File out = new File(www, safeName(name));
            FileOutputStream os = new FileOutputStream(out);
            byte[] buf = new byte[16384];
            int len;
            long total = 0;
            while ((len = is.read(buf)) > 0) {
                os.write(buf, 0, len);
                total += len;
                if (p != null) p.on(60, "复制 " + safeName(name) + " · " + (total / 1024) + " KB");
            }
            os.close();
            is.close();
            r.added++;
        } catch (Exception ex) {
            r.error = String.valueOf(ex.getMessage());
        }
        return r;
    }

    public static Result importTree(Context ctx, Uri treeUri, File www, Progress p) {
        Result r = new Result();
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
            walkTree(ctx, children, www, "", r, p, 0);
        } catch (Exception ex) {
            r.error = String.valueOf(ex.getMessage());
        }
        return r;
    }

    private static void walkTree(Context ctx, Uri children, File www, String prefix,
                                 Result r, Progress p, int depth) {
        if (depth > 12) return;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(children,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    Uri sub = DocumentsContract.buildChildDocumentsUriUsingTree(children, id);
                    walkTree(ctx, sub, www, prefix + safeName(name) + "/", r, p, depth + 1);
                } else {
                    if (!allowed(name)) {
                        r.rejected.add(prefix + name);
                        continue;
                    }
                    Uri file = DocumentsContract.buildDocumentUriUsingTree(children, id);
                    InputStream is = ctx.getContentResolver().openInputStream(file);
                    File out = new File(www, prefix + safeName(name));
                    File parent = out.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    FileOutputStream os = new FileOutputStream(out);
                    byte[] buf = new byte[16384];
                    int len;
                    while ((len = is.read(buf)) > 0) os.write(buf, 0, len);
                    os.close();
                    is.close();
                    r.added++;
                    if (p != null) p.on(40, "复制 " + prefix + safeName(name));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    public static String queryName(Context ctx, Uri uri) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        String p = uri.getLastPathSegment();
        return p == null ? null : safeName(p);
    }

    public static boolean isZip(String name) {
        return name != null && name.toLowerCase().endsWith(".zip");
    }
}