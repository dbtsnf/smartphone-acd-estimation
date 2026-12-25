package org.acd.study;

import org.json.*;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import static org.junit.Assert.*;

public class ServiceTest {
    private JSONObject result(String status) throws JSONException {
        return new JSONObject().put("eye", "right").put("status", status)
                .put("front_quality", "acceptable").put("side_quality", "acceptable")
                .put("model_version", "v1.0").put("acd_mm", 2.86).put("message", "private");
    }

    @Test public void requiresHttpsAndHeaderSafeToken() {
        String endpoint = "https://study.example/v1/estimate";
        assertTrue(Service.configured(endpoint, "secret"));
        for (String bad : new String[]{"http://study.example/v1/estimate", endpoint+"?q=1",
                "https://person:pass@study.example/v1/estimate", "https://study.example/"})
            assertFalse(Service.configured(bad, "secret"));
        assertFalse(Service.configured(endpoint, "secret\r\nInjected: header"));
        assertFalse(Service.configured(endpoint, ""));
    }

    @Test public void sendsSelectedEyeAndTwoDistinctFields() throws Exception {
        for (String eye : new String[]{"left","right"}) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            Service.multipart(bytes, "boundary", eye, new byte[]{65}, new byte[]{66});
            String body = bytes.toString("UTF-8");
            assertTrue(body.contains("name=\"eye\"\r\n\r\n"+eye+"\r\n"));
            assertTrue(body.contains("name=\"front\"; filename=\"front.jpg\"\r\nContent-Type: image/jpeg\r\n\r\nA"));
            assertTrue(body.contains("name=\"side\"; filename=\"side.jpg\"\r\nContent-Type: image/jpeg\r\n\r\nB"));
            assertTrue(body.endsWith("--boundary--\r\n"));
        }
    }

    @Test public void neverDisplaysNumbersFromFailures() throws Exception {
        for (String state : new String[]{"model_unavailable","inference_failure","poor_quality","unsupported_input"}) {
            JSONObject data = new Report(result(state).put("confidence", .8)
                    .put("model_version", JSONObject.NULL), "right").data;
            for (String key : new String[]{"model_version","confidence","acd_mm","message"})
                assertFalse(data.has(key));
        }
    }

    @Test public void rejectsMismatchesAndMalformedSuccess() throws Exception {
        assertThrows(JSONException.class, () -> new Report(result("success"), "left"));
        assertThrows(JSONException.class, () -> new Report(result("unknown"), "right"));
        for (String field : new String[]{"model_version","acd_mm","front_quality","side_quality"})
            assertThrows(JSONException.class, () -> new Report(result("success").put(field, JSONObject.NULL), "right"));
        assertThrows(JSONException.class, () -> new Report(result("success").put("confidence", 2), "right"));
        assertThrows(JSONException.class, () -> new Report(result("success").put("side_quality", "poor"), "right"));
        assertFalse(new Report(result("success"), "right").data.has("confidence"));
        assertEquals(.8, new Report(result("success").put("confidence", .8), "right").data.getDouble("confidence"), 0);
    }
}
