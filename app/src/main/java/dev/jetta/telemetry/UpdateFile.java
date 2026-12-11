package dev.jetta.telemetry;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class UpdateFile extends ContentProvider {
    static Uri uri(Context c) { return Uri.parse("content://" + c.getPackageName() + ".update/verified.apk"); }
    public boolean onCreate() { return true; }
    private File file(Uri uri) {
        if (!uri(getContext()).equals(uri)) throw new IllegalArgumentException("Unknown file");
        return Updates.apk(getContext());
    }
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public String getType(Uri uri) { file(uri); return "application/vnd.android.package-archive"; }
    public Cursor query(Uri uri,String[] cols,String s,String[] a,String sort) {
        File f = file(uri);
        if (cols == null) cols = new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            if (OpenableColumns.SIZE.equals(col)) row.add(f.length());
            else if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add("jetta-update.apk");
            else row.add(null);
        }
        return cursor;
    }
    public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
}
