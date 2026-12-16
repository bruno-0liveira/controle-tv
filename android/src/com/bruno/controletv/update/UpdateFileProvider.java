package com.bruno.controletv.update;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Entrega o APK baixado ao instalador do Android (v3.1), sem
 * biblioteca: equivalente mínimo do FileProvider, só leitura,
 * só arquivos {@code .apk} dentro de {@code cacheDir/updates}.
 * Exportado=false + permissão temporária concedida na Intent
 * de instalação — nenhum outro app enxerga o arquivo.
 */
public final class UpdateFileProvider extends ContentProvider {
    public static final String AUTHORITY =
            "com.bruno.controletv.fileprovider";
    public static final String DIR = "updates";

    /** Uri content:// para o instalador ler o APK. */
    public static Uri uriFor(File apk) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(DIR)
                .appendPath(apk.getName())
                .build();
    }

    @Override public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        if (mode != null && mode.contains("w")) {
            throw new FileNotFoundException(
                    "somente leitura");
        }
        File file = resolve(uri);
        return ParcelFileDescriptor.open(file,
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    /** Só cacheDir/updates/*.apk, sem escapar da pasta. */
    private File resolve(Uri uri) throws FileNotFoundException {
        try {
            java.util.List<String> seg = uri.getPathSegments();
            if (seg.size() != 2 || !DIR.equals(seg.get(0))) {
                throw new FileNotFoundException("caminho inválido");
            }
            String name = seg.get(1);
            if (!name.endsWith(".apk") || name.contains("/")
                    || name.contains("..")) {
                throw new FileNotFoundException("arquivo inválido");
            }
            File dir = new File(getContext().getCacheDir(), DIR);
            File file = new File(dir, name);
            String dirPath = dir.getCanonicalPath();
            if (!file.getCanonicalPath()
                    .startsWith(dirPath + File.separator)
                    || !file.isFile()) {
                throw new FileNotFoundException("não encontrado");
            }
            return file;
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException(String.valueOf(e));
        }
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection,
                        String selection, String[] selectionArgs,
                        String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection,
                      String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values,
                      String selection, String[] selectionArgs) {
        return 0;
    }
}
