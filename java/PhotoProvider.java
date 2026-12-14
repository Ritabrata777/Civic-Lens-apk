package in.civiclens.app;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.UUID;

// A camera receives a grant for one randomly named JPEG only.
public final class PhotoProvider extends ContentProvider {
    static final String AUTHORITY = "in.civiclens.app.photo";
    static Uri create(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), "capture");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File file : old)
            if (file.lastModified() < System.currentTimeMillis() - 86400000L) file.delete();
        File file = new File(dir, UUID.randomUUID() + ".jpg");
        if (!file.createNewFile()) throw new IOException();
        return Uri.parse("content://" + AUTHORITY + "/" + file.getName());
    }

    static File resolve(Context context, Uri uri) {
        String name = uri.getLastPathSegment();
        if (!AUTHORITY.equals(uri.getAuthority()) || name == null ||
                !name.matches("[0-9a-f-]{36}\\.jpg")) throw new SecurityException();
        return new File(new File(context.getCacheDir(), "capture"), name);
    }

    public boolean onCreate() { return true; }
    public String getType(Uri uri) { return "image/jpeg"; }
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(resolve(getContext(), uri),
                mode.equals("r") ? ParcelFileDescriptor.MODE_READ_ONLY :
                ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_TRUNCATE);
    }
    public Cursor query(Uri uri, String[] cols, String where, String[] args, String order) {
        File f = resolve(getContext(), uri);
        if (cols == null) cols = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String col : cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add(f.getName());
            else if (OpenableColumns.SIZE.equals(col)) row.add(f.length());
            else row.add(null);
        }
        return cursor;
    }
    public int delete(Uri u,String s,String[] a){return 0;}
    public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
}
