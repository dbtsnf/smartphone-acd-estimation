package org.acd.study;

import org.json.*;

/** Whitelist fields before display or local history storage. Never store server prose. */
final class Report {
    final JSONObject data = new JSONObject();
    final int status;

    static Report offline(String eye) throws JSONException {
        return new Report(eye);
    }

    private Report(String eye) throws JSONException {
        if (!"left".equals(eye) && !"right".equals(eye)) throw new JSONException("eye");
        data.put("eye", eye).put("status", "offline");
        status = R.string.offline_done;
    }

    Report(JSONObject source, String expectedEye) throws JSONException {
        if (!expectedEye.equals(source.getString("eye"))
                || !("left".equals(expectedEye) || "right".equals(expectedEye)))
            throw new JSONException("eye");
        data.put("eye", expectedEye);
        String state = source.getString("status");
        data.put("status", state);
        status = switch (state) {
            case "success" -> R.string.success;
            case "poor_quality" -> R.string.poor_quality;
            case "unsupported_input" -> R.string.unsupported_input;
            case "model_unavailable" -> R.string.model_unavailable;
            case "inference_failure" -> R.string.inference_failure;
            default -> throw new JSONException("status");
        };
        for (String field : new String[]{"front_quality", "side_quality"}) {
            String quality = source.getString(field);
            qualityLabel(quality);
            if ("success".equals(state) && !"acceptable".equals(quality)) throw new JSONException(field);
            data.put(field, quality);
            String key = field.replace("_quality", "_reason");
            String reason = source.optString(key, "");
            if (!"acceptable".equals(quality) && reasonLabel(reason) != 0)
                data.put(key, reason);
        }
        String version = source.isNull("model_version") ? "" : source.optString("model_version");
        if (source.opt("model_version") instanceof String && !"null".equalsIgnoreCase(version)
                && version.matches("[a-zA-Z0-9._+-]{1,96}")) data.put("model_version", version);
        if ("success".equals(state)) {
            if (!data.has("model_version")) throw new JSONException("model_version");
            double depth = source.getDouble("acd_mm");
            if (!(source.get("acd_mm") instanceof Number) || !Double.isFinite(depth) || depth <= 0)
                throw new JSONException("acd_mm");
            data.put("acd_mm", depth);
            // The API contract reserves non-null confidence for calibrated outputs.
            if (!source.isNull("confidence")) {
                double confidence = source.getDouble("confidence");
                if (!(source.get("confidence") instanceof Number) || !Double.isFinite(confidence)
                        || confidence < 0 || confidence > 1) throw new JSONException("confidence");
                data.put("confidence", confidence);
            }
        }
    }

    static int reasonLabel(String reason) {
        return switch (reason) {
            case "invalid_image" -> R.string.retry_format;
            case "low_resolution" -> R.string.retry_size;
            case "exposure" -> R.string.retry_exposure;
            case "blur" -> R.string.retry_blur;
            case "multiple_eyes" -> R.string.retry_one;
            case "eye_not_found" -> R.string.retry_missing;
            case "off_center" -> R.string.retry_center;
            case "duplicate" -> R.string.retry_duplicate;
            case "wrong_view" -> R.string.retry_angle;
            default -> 0;
        };
    }

    static int qualityLabel(String quality) throws JSONException {
        return switch (quality) {
            case "acceptable" -> R.string.acceptable;
            case "poor" -> R.string.poor;
            case "unsupported" -> R.string.unsupported;
            default -> throw new JSONException("quality");
        };
    }
}
