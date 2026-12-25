package org.acd.study;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import androidx.exifinterface.media.ExifInterface;
import java.io.*;

/** Holds only metadata-free, upright pixels in session memory. */
final class Photo {
    final byte[] jpeg;
    final Bitmap preview;
    final Integer issue;

    private Photo(Bitmap bitmap) throws IOException {
        issue = Math.min(bitmap.getWidth(), bitmap.getHeight()) < 200
                ? Integer.valueOf(R.string.retry_size) : Quality.check(bitmap);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, bytes)
                || bytes.size() > 8 * 1024 * 1024) throw new IOException();
        jpeg = bytes.toByteArray();
        float ratio = Math.min(1f, 640f / Math.max(bitmap.getWidth(), bitmap.getHeight()));
        preview = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth()*ratio)),
                Math.max(1, Math.round(bitmap.getHeight()*ratio)), true);
        if (bitmap != preview) bitmap.recycle();
    }

    static Photo read(InputStream input) throws IOException {
        try (InputStream source = input) {
            if (source == null) throw new IOException();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int n; (n = source.read(buffer)) != -1;) {
                if (bytes.size() + n > 20 * 1024 * 1024) throw new IOException();
                bytes.write(buffer, 0, n);
            }
            byte[] raw = bytes.toByteArray();
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
            if (Math.min(opts.outWidth, opts.outHeight) < 1) throw new IOException();
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 2400)
                opts.inSampleSize *= 2;
            ExifInterface exif = new ExifInterface(new ByteArrayInputStream(raw));
            Bitmap image = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
            if (image == null) throw new IOException();
            Matrix orientation = new Matrix();
            if (exif.isFlipped()) orientation.postScale(-1, 1);
            orientation.postRotate(exif.getRotationDegrees());
            Bitmap upright = Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(),
                    orientation, true);
            if (upright != image) image.recycle();
            return new Photo(upright);
        }
    }
}
