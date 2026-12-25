package org.acd.study;

import org.junit.Test;
import static org.junit.Assert.*;

public class StudyOptionsTest {
    @Test public void togglesTamilAndEnglish() {
        assertEquals("ta", StudyOptions.nextLocale("en"));
        assertEquals("en", StudyOptions.nextLocale("ta"));
        assertEquals("ta", StudyOptions.nextLocale("fr"));
    }

    @Test public void usesParticipantLaterality() {
        assertEquals(R.string.left, StudyOptions.eyeLabel("left"));
        assertEquals(R.string.right, StudyOptions.eyeLabel("right"));
        assertThrows(IllegalArgumentException.class, () -> StudyOptions.eyeLabel("both"));
    }
}
