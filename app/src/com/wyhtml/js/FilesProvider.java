package com.wyhtml.js;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;

/**
 * 只需要把下载目录里的 APK 分享/安装出去，自建一个轻量 ContentProvider。
 * 只放行下载目录与应用私有目录，避免变成任意文件读取口子。
 */
public class FilesProvider extends ContentProvider {

    public static final String AUTHORITY = "com.wyhtml.js.files";

    public static Uri uriFor(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath("file").appendPath(Uri.encode(f.getAbsolutePath())).build();
    }

    private static File resolve(Uri uri) {
        String enc = uri.getLastPathSegment();
        if (enc == null) return null;
        File f = new File(Uri.decode(enc));
        String path = f.getAbsolutePath();
        String download = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS).getAbsolutePath();
        if (path.startsWith(download)) return f;
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        File f = resolve(uri);
        if (f == null) throw new java.io.FileNotFoundException("不允许的路径");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        File f = resolve(uri);
        if (f == null) return null;
        String name = f.getName();
        if (name.endsWith(".apk")) return "application/vnd.android.package-archive";
        int dot = name.lastIndexOf('.');
        if (dot < 0) return "*/*";
        String ext = name.substring(dot + 1).toLowerCase();
        String t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return t == null ? "*/*" : t;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File f = resolve(uri);
        if (f == null) return null;
        MatrixCursor c = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}