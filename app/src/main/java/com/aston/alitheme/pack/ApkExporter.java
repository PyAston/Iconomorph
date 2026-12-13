
package com.aston.alitheme.pack;


import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.io.IOException;

public class ApkExporter
{
    private static final String APK_MIME =
            "application/vnd.android.package-archive";

    private final Context context;

    public ApkExporter(Context context)
    {
        this.context = context.getApplicationContext();
    }

    public Intent createExportIntent(String fileName)
    {
        Intent intent;

        intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);

        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(APK_MIME);
        intent.putExtra(Intent.EXTRA_TITLE, fileName);

        return intent;
    }

    public long export(File source, Uri destination)
            throws IOException
    {
        byte[] buffer;
        int length;
        long total;

        if (source == null || !source.isFile())
        {
            throw new IOException("APK file unavailable");
        }

        buffer = new byte[8192];
        total = 0;

        try (FileInputStream input = new FileInputStream(source);
             OutputStream output = context.getContentResolver()
                     .openOutputStream(destination, "wt"))
        {
            if (output == null)
            {
                throw new IOException("Cannot open destination");
            }

            while ((length = input.read(buffer)) != -1)
            {
                output.write(buffer, 0, length);
                total += length;
            }

            output.flush();
        }

        return total;
    }
}
