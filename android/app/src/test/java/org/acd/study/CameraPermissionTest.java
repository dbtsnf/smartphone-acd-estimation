package org.acd.study;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.acd.study.CameraPermission.*;

public class CameraPermissionTest {
    @Test public void existingGrantAndNewGrantBothStartCamera() {
        assertEquals(START, decide(true, false));
        assertEquals(START, decide(true, true));
    }

    @Test public void denialDoesNotLoopOrOpenCamera() {
        assertEquals(REQUEST, decide(false, false));
        assertEquals(DENIED, decide(false, true));
    }
}
