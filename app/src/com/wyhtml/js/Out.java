package com.wyhtml.js;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;

/** 安装、分享、打开所在目录 */
public class Out {

    public static Uri uriFor(Context ctx, File f) {
        return FilesProvider.uriFor(f);
    }

    public static void install(Context ctx, File f) {
        Uri uri = uriFor(ctx, f);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(ctx, "没有可用的安装器", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    public static void openFolder(Context ctx, File f) {
        try {
            Uri uri = uriFor(ctx, f.getParentFile());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "resource/folder");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(ctx, "文件在下载目录：" + f.getName(),
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }
}