package org.acd.study;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class QualityTest {
    private final int[] pixels = new int[160 * 160];

    private Integer result() {
        return Quality.checkLuma(pixels, 160, 160);
    }

    @Test public void exposurePrecedesFocus() {
        assertEquals(Integer.valueOf(R.string.cam_dark), result());
        Arrays.fill(pixels, 230);
        assertEquals(Integer.valueOf(R.string.cam_glare), result());
        Arrays.fill(pixels, 100);
        for (int i = 0; i < pixels.length; i += 3) pixels[i] = 255;
        assertEquals(Integer.valueOf(R.string.cam_glare), result());
    }

    @Test public void sharpEdgesRequiredInCenter() {
        Arrays.fill(pixels, 120);
        assertEquals(Integer.valueOf(R.string.cam_focus), result());
        for (int i = 0; i < pixels.length; i += 8) pixels[i] = 170;
        assertNull(result());
        for (int row = 32; row < 128; row++)
            Arrays.fill(pixels, row * 160 + 31, row * 160 + 129, 120);
        assertEquals(Integer.valueOf(R.string.cam_focus), result());
    }
}
