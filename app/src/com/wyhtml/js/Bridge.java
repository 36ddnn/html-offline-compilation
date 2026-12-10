package com.wyhtml.js;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import com.wyhtml.js.apk.Builder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 网页界面与原生能力之间的桥 */
public class Bridge {

    public static final int REQ_ICON = 11;
    public static final int REQ_FILES = 12;
    public static final int REQ_FOLDER = 13;
    public static final int REQ_ZIP = 14;
    public static final int REQ_STORAGE = 15;

    public interface Host {
        Activity activity();

        void startForResult(Intent intent, int code);

        void runJs(String js);
    }

    private final Host host;
    private final Store store;

    private String pendingToken;
    private String pendingProject;
    private String pendingPublishId;
    private String pendingPublishToken;

    public Bridge(Host host) {
        this.host = host;
        this.store = new Store(host.activity());
    }

    private Activity act() {
        return host.activity();
    }

    // ---------------- 基础数据 ----------------

    @JavascriptInterface
    public String state() {
        try {
            JSONObject o = new JSONObject();
            o.put("version", "1.0.0");
            JSONArray arr = store.load();
            JSONArray list = new JSONArray();
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject p = arr.optJSONObject(i);
                if (p == null) continue;
                File www = store.www(p.optString("id"));
                p.put("fileCount", Store.listFiles(www).size());
                p.put("icon", iconData(p.optString("id")));
                list.put(p);
            }
            o.put("projects", list);
            return o.toString();
        } catch (Exception e) {
            return "{\"projects\":[]}";
        }
    }

    @JavascriptInterface
    public String create(String json) {
        try {
            JSONObject in = new JSONObject(json);
            JSONObject p = new JSONObject();
            String id = Store.newId();
            p.put("id", id);
            p.put("name", in.optString("name", "未命名"));
            String pkg = in.optString("pkg", "");
            if (pkg.isEmpty()) pkg = "com.wyhtml." + Store.randomLetters(4) + "." + Store.randomLetters(4);
            p.put("pkg", pkg);
            p.put("versionName", in.optString("versionName", "1.0.0"));
            p.put("versionCode", in.optInt("versionCode", 1));
            p.put("developer", in.optString("developer", ""));
            p.put("perms", in.optJSONArray("perms") == null ? new JSONArray() : in.optJSONArray("perms"));
            p.put("createdAt", System.currentTimeMillis());
            p.put("updatedAt", System.currentTimeMillis());
            store.put(p);
            store.www(id);
            File pend = pendingIcon();
            if (pend.exists()) {
                java.io.InputStream is2 = new java.io.FileInputStream(pend);
                FileOutputStream os2 = new FileOutputStream(store.icon(id));
                byte[] b = new byte[8192];
                int n;
                while ((n = is2.read(b)) > 0) os2.write(b, 0, n);
                os2.close();
                is2.close();
                pend.delete();
            }
            return "{\"ok\":true,\"id\":\"" + id + "\"}";
        } catch (Exception e) {
            android.util.Log.e("WY", "create failed", e);
            return "{\"ok\":false,\"msg\":\"" + esc(String.valueOf(e.getMessage())) + "\"}";
        }
    }

    @JavascriptInterface
    public String diag() {
        StringBuilder sb = new StringBuilder();
        java.io.File dir = act().getFilesDir();
        java.io.File[] kids = dir.listFiles();
        if (kids != null) for (java.io.File k : kids) sb.append(k.getName()).append(';');
        return sb.toString();
    }

    @JavascriptInterface
    public String update(String json) {
        try {
            JSONObject in = new JSONObject(json);
            String id = in.optString("id");
            JSONObject p = store.find(id);
            if (p == null) return "{\"ok\":false}";
            String[] keys = {"name", "pkg", "versionName", "developer"};
            for (String k : keys) if (in.has(k)) p.put(k, in.optString(k));
            if (in.has("versionCode")) p.put("versionCode", in.optInt("versionCode", 1));
            if (in.has("perms")) p.put("perms", in.optJSONArray("perms"));
            p.put("updatedAt", System.currentTimeMillis());
            store.put(p);
            return "{\"ok\":true}";
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String project(String id) {
        JSONObject p = store.find(id);
        if (p == null) return "{}";
        try {
            p.put("fileCount", Store.listFiles(store.www(id)).size());
            p.put("icon", iconData(id));
        } catch (Exception ignored) {
        }
        return p.toString();
    }

    @JavascriptInterface
    public void remove(String id) {
        store.remove(id);
    }

    // ---------------- 文件 ----------------

    @JavascriptInterface
    public String files(String id) {
        JSONArray out = new JSONArray();
        try {
            List<String[]> list = Store.listFiles(store.www(id));
            for (String[] f : list) {
                JSONObject o = new JSONObject();
                o.put("p", f[0]);
                o.put("s", Long.parseLong(f[1]));
                out.put(o);
            }
        } catch (Exception ignored) {
        }
        return out.toString();
    }

    @JavascriptInterface
    public String read(String id, String path) {
        try {
            File f = new File(store.www(id), path);
            if (!f.exists()) return "";
            return new String(Store.readAll(f), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    @JavascriptInterface
    public String write(String id, String path, String text) {
        try {
            File f = new File(store.www(id), path);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileOutputStream os = new FileOutputStream(f);
            os.write(text.getBytes("UTF-8"));
            os.close();
            touch(id);
            return "{\"ok\":true}";
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String mkfile(String id, String path) {
        try {
            File f = new File(store.www(id), path);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (!f.exists()) f.createNewFile();
            touch(id);
            return "{\"ok\":true}";
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    @JavascriptInterface
    public String rmpath(String id, String path) {
        try {
            Store.deleteDir(new File(store.www(id), path));
            touch(id);
            return "{\"ok\":true}";
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    private void touch(String id) {
        JSONObject p = store.find(id);
        if (p != null) {
            try {
                p.put("updatedAt", System.currentTimeMillis());
                store.put(p);
            } catch (Exception ignored) {
            }
        }
    }

    // ---------------- 图标 ----------------

    @JavascriptInterface
    public String iconData(String id) {
        File f = id == null || id.isEmpty() ? pendingIcon() : store.icon(id);
        if (!f.exists()) return "";
        try {
            byte[] b = Store.readAll(f);
            return "data:image/png;base64," + Base64.encodeToString(b, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private File pendingIcon() {
        return new File(act().getFilesDir(), "pending_icon.png");
    }

    @JavascriptInterface
    public void chooseIcon(String id, String token) {
        pendingProject = id;
        pendingToken = token;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        host.startForResult(i, REQ_ICON);
    }

    // ---------------- 导入 ----------------

    @JavascriptInterface
    public void addFiles(String id, String token, String mode) {
        pendingProject = id;
        pendingToken = token;
        Intent i;
        if ("folder".equals(mode)) {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            host.startForResult(i, REQ_FOLDER);
        } else if ("zip".equals(mode)) {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            host.startForResult(i, REQ_ZIP);
        } else {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            host.startForResult(i, REQ_FILES);
        }
    }

    void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_ICON) {
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                final String id = pendingProject;
                final String token = pendingToken;
                final Uri uri = data.getData();
                new Thread(() -> {
                    try {
                        Bitmap bm = Icons.load(act(), uri);
                        File target = (id == null || id.isEmpty()) ? pendingIcon() : store.icon(id);
                        File parent = target.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        Icons.saveProjectIcon(bm, target);
                        bm.recycle();
                        emitDone(token, "{\"icon\":\"" + iconData(id) + "\"}");
                    } catch (Exception e) {
                        emitError(token, "图标读取失败");
                    }
                }).start();
            } else {
                emitError(pendingToken, "已取消");
            }
            return;
        }

        if (requestCode == REQ_FILES || requestCode == REQ_FOLDER || requestCode == REQ_ZIP) {
            if (resultCode != Activity.RESULT_OK || data == null) {
                emitError(pendingToken, "已取消");
                return;
            }
            final String id = pendingProject;
            final String token = pendingToken;
            final File www = store.www(id);
            final java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            final Uri tree = data.getData();
            final int code = requestCode;
            new Thread(() -> {
                Importer.Result total = new Importer.Result();
                Importer.Progress pg = (pct, label) -> emitProgress(token, pct, label);
                try {
                    if (code == REQ_FOLDER) {
                        total = Importer.importTree(act(), tree, www, pg);
                    } else {
                        for (Uri u : uris) {
                            String name = Importer.queryName(act(), u);
                            Importer.Result r = Importer.isZip(name)
                                    ? Importer.importZip(act(), u, www, pg)
                                    : Importer.importSingle(act(), u, www, pg);
                            total.added += r.added;
                            total.rejected.addAll(r.rejected);
                            if (r.error != null) total.error = r.error;
                        }
                    }
                    JSONObject done = new JSONObject();
                    done.put("added", total.added);
                    done.put("rejected", new JSONArray(total.rejected));
                    if (total.error != null) done.put("error", total.error);
                    done.put("fileCount", Store.listFiles(www).size());
                    emitDone(token, done.toString());
                } catch (Exception e) {
                    emitError(token, "导入失败：" + e.getMessage());
                }
            }).start();
            return;
        }

        if (requestCode == REQ_STORAGE) {
            boolean granted = Build.VERSION.SDK_INT < 23
                    || act().checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                emitError(pendingPublishToken, "没有存储权限，无法保存到下载目录");
                return;
            }
            startPublish(pendingPublishId, pendingPublishToken);
        }
    }

    // ---------------- 预览与发布 ----------------

    @JavascriptInterface
    public void preview(String id) {
        Intent i = new Intent(act(), PreviewActivity.class);
        i.putExtra("id", id);
        i.putExtra("base", store.www(id).getAbsolutePath());
        act().startActivity(i);
    }

    @JavascriptInterface
    public void publish(String id, String token) {
        if (Build.VERSION.SDK_INT < 29
                && act().checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingPublishId = id;
            pendingPublishToken = token;
            act().requestPermissions(
                    new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        startPublish(id, token);
    }

    private void startPublish(final String id, final String token) {
        new Thread(() -> {
            try {
                JSONObject p = store.find(id);
                if (p == null) {
                    emitError(token, "项目不存在");
                    return;
                }
                byte[] template;
                java.io.InputStream is = act().getAssets().open("template.apk");
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
                is.close();
                template = bo.toByteArray();

                Map<String, byte[]> web = new HashMap<>();
                File www = store.www(id);
                String entry = null;
                for (String[] f : Store.listFiles(www)) {
                    web.put(f[0], Store.readAll(new File(www, f[0])));
                    if (entry == null && f[0].toLowerCase().endsWith(".html")) entry = f[0];
                }
                if (entry != null && !web.containsKey("index.html")) {
                    web.put("index.html", ("<!DOCTYPE html><meta charset=\"utf-8\">"
                            + "<meta http-equiv=\"refresh\" content=\"0;url=" + entry + "\">")
                            .getBytes("UTF-8"));
                }

                List<String> iconNames = Builder.iconEntries(template);
                Map<String, byte[]> icons = Icons.build(store.icon(id), iconNames);

                Builder.Spec spec = new Builder.Spec();
                spec.pkg = p.optString("pkg");
                spec.appName = p.optString("name", "应用");
                spec.versionName = p.optString("versionName", "1.0.0");
                int vc = p.optInt("versionCode", 0);
                if (vc <= 0) vc = codeFromName(spec.versionName);
                spec.versionCode = Math.max(1, vc);
                spec.developer = p.optString("developer", "");
                Set<String> perms = new HashSet<>();
                JSONArray pa = p.optJSONArray("perms");
                if (pa != null) for (int i = 0; i < pa.length(); i++) perms.add(pa.optString(i));
                spec.permissions = perms;

                final String tok = token;
                byte[] apk = Builder.build(template, web, icons, spec,
                        (pct, label) -> emitProgress(tok, pct, label));

                String fileName = safeFileName(spec.appName) + "-" + spec.versionName + ".apk";
                JSONObject saved = saveToDownload(fileName, apk);
                emitDone(token, saved.toString());
            } catch (Exception e) {
                android.util.Log.e("wyhtml", "publish failed", e);
                emitError(token, "打包失败：" + e.getMessage());
            }
        }).start();
    }

    private static String safeFileName(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }

    private static int codeFromName(String v) {
        try {
            String[] parts = (v == null ? "" : v).trim().split("\\.");
            int a = parts.length > 0 ? Integer.parseInt(parts[0]) : 1;
            int b = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int c = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            int code = a * 10000 + b * 100 + c;
            return code > 0 ? code : 1;
        } catch (Exception e) {
            return 1;
        }
    }

    private JSONObject saveToDownload(String fileName, byte[] apk) throws Exception {
        JSONObject o = new JSONObject();
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                act().getContentResolver().delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                                + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                        new String[]{fileName, Environment.DIRECTORY_DOWNLOADS + "/"});
            } catch (Exception ignore) {
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = act().getContentResolver()
                    .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IllegalStateException("无法写入下载目录");
            java.io.OutputStream os = act().getContentResolver().openOutputStream(uri);
            os.write(apk);
            os.close();
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            act().getContentResolver().update(uri, done, null, null);
            o.put("uri", uri.toString());
            o.put("path", Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS).getAbsolutePath() + "/" + fileName);
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, fileName);
            FileOutputStream os = new FileOutputStream(f);
            os.write(apk);
            os.close();
            o.put("path", f.getAbsolutePath());
            o.put("uri", Uri.fromFile(f).toString());
        }
        o.put("name", fileName);
        o.put("size", apk.length);
        return o;
    }

    // ---------------- 打开 / 分享 ----------------

    @JavascriptInterface
    public void actOnApk(String path, String action) {
        try {
            File f = new File(path);
            if (!f.exists()) {
                toast("文件已不在下载目录");
                return;
            }
            if ("share".equals(action)) {
                Uri u = com.wyhtml.js.Out.uriFor(act(), f);
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("application/vnd.android.package-archive");
                i.putExtra(Intent.EXTRA_STREAM, u);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                act().startActivity(Intent.createChooser(i, "分享安装包"));
            } else if ("folder".equals(action)) {
                com.wyhtml.js.Out.openFolder(act(), f);
            } else {
                com.wyhtml.js.Out.install(act(), f);
            }
        } catch (Exception e) {
            toast("打开失败：" + e.getMessage());
        }
    }

    private void toast(String s) {
        android.widget.Toast.makeText(act(), s, android.widget.Toast.LENGTH_SHORT).show();
    }

    // ---------------- 事件 ----------------

    private void emitProgress(String token, int pct, String label) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "progress");
            o.put("token", token);
            o.put("pct", pct);
            o.put("label", label);
            emit(o);
        } catch (Exception ignored) {
        }
    }

    private void emitDone(String token, String payload) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "done");
            o.put("token", token);
            o.put("data", new JSONObject(payload));
            emit(o);
        } catch (Exception ignored) {
        }
    }

    private void emitError(String token, String msg) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "error");
            o.put("token", token);
            o.put("msg", msg);
            emit(o);
        } catch (Exception ignored) {
        }
    }

    private void emit(JSONObject o) {
        host.runJs("window.wyEvent && window.wyEvent(" + JSONObject.quote(o.toString()) + ")");
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\"", "'");
    }
}