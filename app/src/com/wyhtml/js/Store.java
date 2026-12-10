package com.wyhtml.js;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 项目存储：元数据在 projects.json，网页文件在 projects/<id>/www */
public class Store {

    private final Context ctx;
    private final File root;
    private final File index;

    public Store(Context ctx) {
        this.ctx = ctx;
        this.root = new File(ctx.getFilesDir(), "projects");
        if (!root.exists()) root.mkdirs();
        this.index = new File(ctx.getFilesDir(), "projects.json");
    }

    public synchronized JSONArray load() {
        try {
            if (!index.exists()) return new JSONArray();
            byte[] b = readAll(index);
            return new JSONArray(new String(b, "UTF-8"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public synchronized void save(JSONArray arr) {
        try {
            FileOutputStream os = new FileOutputStream(index);
            os.write(arr.toString().getBytes("UTF-8"));
            os.close();
        } catch (Exception ignored) {
        }
    }

    public JSONObject find(String id) {
        JSONArray arr = load();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    public void put(JSONObject obj) {
        try {
            JSONArray arr = load();
            boolean replaced = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && obj.optString("id").equals(o.optString("id"))) {
                    arr.put(i, obj);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) arr.put(obj);
            save(arr);
        } catch (Exception ignored) {
        }
    }

    public void remove(String id) {
        JSONArray arr = load();
        JSONArray out = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) continue;
            out.put(o);
        }
        save(out);
        deleteDir(dir(id));
    }

    public File dir(String id) {
        return new File(root, id);
    }

    public File www(String id) {
        File f = new File(dir(id), "www");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public File icon(String id) {
        return new File(dir(id), "icon.png");
    }

    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public static String randomLetters(int n) {
        String abc = "abcdefghijklmnopqrstuvwxyz";
        StringBuilder sb = new StringBuilder();
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < n; i++) sb.append(abc.charAt(r.nextInt(abc.length())));
        return sb.toString();
    }

    public static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    public static byte[] readAll(File f) throws Exception {
        FileInputStream is = new FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        is.close();
        return bo.toByteArray();
    }

    /** www 目录下的文件清单（相对路径 + 字节数） */
    public static List<String[]> listFiles(File base) {
        List<String[]> out = new ArrayList<>();
        walk(base, "", out);
        return out;
    }

    private static void walk(File dir, String prefix, List<String[]> out) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            if (k.isDirectory()) {
                walk(k, prefix + k.getName() + "/", out);
            } else {
                out.add(new String[]{prefix + k.getName(), String.valueOf(k.length())});
            }
        }
    }
}