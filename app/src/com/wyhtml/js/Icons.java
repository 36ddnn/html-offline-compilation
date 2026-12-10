package com.wyhtml.js;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 把用户选的图标裁成各密度需要的尺寸 */
public class Icons {

    public static Bitmap load(Context ctx, Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream is = ctx.getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(is, null, o);
        is.close();
        int sample = 1;
        int max = Math.max(o.outWidth, o.outHeight);
        while (max / sample > 1024) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        is = ctx.getContentResolver().openInputStream(uri);
        Bitmap bm = BitmapFactory.decodeStream(is, null, o2);
        is.close();
        return bm;
    }

    public static void saveProjectIcon(Bitmap src, File dst) throws Exception {
        Bitmap crop = square(src, 192);
        FileOutputStream os = new FileOutputStream(dst);
        crop.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
    }

    public static Map<String, byte[]> build(File iconFile, List<String> entries) throws Exception {
        Map<String, byte[]> out = new HashMap<>();
        if (iconFile == null || !iconFile.exists()) return out;
        Bitmap src = BitmapFactory.decodeFile(iconFile.getAbsolutePath());
        if (src == null) return out;
        for (String e : entries) {
            int size = sizeFor(e);
            Bitmap bm = square(src, size);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.PNG, 100, bo);
            out.put(e, bo.toByteArray());
            bm.recycle();
        }
        src.recycle();
        return out;
    }

    private static int sizeFor(String entry) {
        if (entry.contains("xxxhdpi")) return 192;
        if (entry.contains("xxhdpi")) return 144;
        if (entry.contains("xhdpi")) return 96;
        if (entry.contains("hdpi")) return 72;
        return 48;
    }

    private static Bitmap square(Bitmap src, int size) {
        int w = src.getWidth();
        int h = src.getHeight();
        int side = Math.min(w, h);
        int x = (w - side) / 2;
        int y = (h - side) / 2;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawBitmap(src, new Rect(x, y, x + side, y + side),
                new Rect(0, 0, size, size), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }
}