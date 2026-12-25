package org.acd.study;

import android.graphics.Bitmap;

/** Exposure and edge heuristics, not a clinical assessment. */
public final class Quality {
    private Quality() {}

    public static Integer check(Bitmap image) {
        int width = image.getWidth(), height = image.getHeight();
        float scale = Math.min(1f, 480f / Math.max(width, height));
        int w = Math.max(1, Math.round(width * scale));
        int h = Math.max(1, Math.round(height * scale));
        Bitmap sample = Bitmap.createScaledBitmap(image, w, h, true);
        int[] pixels = new int[w * h];
        sample.getPixels(pixels, 0, w, 0, 0, w, h);
        if (sample != image) sample.recycle();
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            pixels[i] = (77 * ((p >> 16) & 255) + 150 * ((p >> 8) & 255)
                    + 29 * (p & 255)) >> 8;
        }
        return checkLuma(pixels, w, h);
    }

    static Integer checkLuma(int[] y, int w, int h) {
        if (Math.min(w, h) < 120) return R.string.cam_focus;
        long sum = 0, energy = 0;
        int count = 0, clipped = 0;
        // Exclude the periphery so a bright background cannot mask a dark subject.
        for (int row = h / 5; row < h - h / 5; row++) {
            for (int x = w / 5; x < w - w / 5; x++) {
                int i = row * w + x;
                sum += y[i];
                if (y[i] >= 250) clipped++;
                int lap = 4 * y[i] - y[i - 1] - y[i + 1] - y[i - w] - y[i + w];
                energy += lap * lap;
                count++;
            }
        }
        if (sum < 50L * count) return R.string.cam_dark;
        if (sum > 220L * count || clipped > count / 5) return R.string.cam_glare;
        if (energy < 65L * count) return R.string.cam_focus;
        return null;
    }
}
