package org.acd.study;

import org.json.JSONException;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineTest {
    @Test public void localHistoryContainsOnlyEyeAndStatusBeforeTimestamp() throws Exception {
        for (String eye : new String[]{"left", "right"}) {
            Report result = Report.offline(eye);
            assertEquals(2, result.data.length());
            assertEquals("offline", result.data.getString("status"));
            assertEquals(eye, result.data.getString("eye"));
            assertThrows(JSONException.class, () -> new Report(result.data, eye));
        }
        assertThrows(JSONException.class, () -> Report.offline("both"));
    }
}
