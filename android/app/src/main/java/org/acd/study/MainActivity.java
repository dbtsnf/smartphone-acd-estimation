package org.acd.study;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.*;
import androidx.appcompat.app.*;
import androidx.core.os.LocaleListCompat;
import org.json.*;
import java.io.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.*;

public final class MainActivity extends AppCompatActivity {
    private static final int TEAL = 0xff006c65, INK = 0xff123448;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Photo[] photos = new Photo[2];
    private SharedPreferences prefs;
    private LinearLayout page;
    private boolean gallery, busy, atHome;
    private int viewIndex;
    private String eye, token = "";
    private final ActivityResultLauncher<String> picker = registerForActivityResult(
            new GetContent(), uri -> { if (uri != null && eye != null) load(uri, null); });
    private final ActivityResultLauncher<Intent> camera = registerForActivityResult(
            new StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                String path = result.getData().getStringExtra("path");
                if (path == null) return;
                File file = new File(path);
                if (!getCacheDir().equals(file.getParentFile()) || !file.getName().startsWith("capture-")) return;
                if (eye == null) file.delete();
                else load(null, file);
            });

    @Override protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("study", MODE_PRIVATE);
        if (prefs.contains("locale")) AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(prefs.getString("locale", "en")));
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        File[] stale = getCacheDir().listFiles((dir, name) -> name.startsWith("capture-"));
        if (state == null && stale != null) for (File f : stale) f.delete();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (busy) return;
                if (atHome) finish();
                else home();
            }
        });
        home();
    }

    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    private void screen(int title) {
        atHome = false;
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(0xfff2f8f8);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(26), dp(24), dp(32));
        scroll.addView(page);
        setContentView(scroll);
        label(getString(R.string.app_name), 15, TEAL);
        label(getString(title), 29, INK);
    }

    private void label(String text, int size, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        if (size != 17) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0, dp(6), 0, dp(10));
        page.addView(v);
    }

    private void note(int id) { label(getString(id), 17, INK); }

    private Button button(int id, Runnable action) {
        Button b = new Button(this);
        b.setText(id);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setMinHeight(dp(56));
        boolean primary = id == R.string.start || id == R.string.finish_check ||
                id == R.string.agree || id == R.string.capture || id == R.string.pick;
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setCornerRadius(dp(14));
        shape.setColor(primary ? TEAL : Color.WHITE);
        shape.setStroke(dp(1), primary ? TEAL : 0xffc8dfdf);
        b.setBackgroundTintList(null);
        b.setBackground(shape);
        b.setTextColor(primary ? Color.WHITE : TEAL);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(5), 0, dp(5));
        page.addView(b, params);
        return b;
    }

    private void clear() {
        photos[0] = photos[1] = null;
        eye = null;
    }

    private void home() {
        clear();
        screen(R.string.offline_title);
        atHome = true;
        label(getString(R.string.local_only), 16, TEAL);
        note(R.string.steps);
        button(R.string.start, () -> consent(false));
        button(R.string.gallery_local, () -> consent(true));
        button(R.string.history, this::history);
        button(R.string.language, () -> {
            String next = StudyOptions.nextLocale(getResources().getConfiguration().getLocales().get(0).getLanguage());
            prefs.edit().putString("locale", next).apply();
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next));
        });
        note(R.string.disclaimer);
    }

    private void consent(boolean fromGallery) {
        gallery = fromGallery;
        screen(R.string.permission);
        note(R.string.disclaimer);
        note(R.string.collection);
        button(R.string.agree, () -> {
            screen(R.string.choose);
            note(R.string.same_eye);
            button(R.string.left, () -> select("left"));
            button(R.string.right, () -> select("right"));
            button(R.string.cancel, this::home);
        });
        button(R.string.cancel, this::home);
    }

    private void select(String value) {
        eye = value;
        review();
    }

    private void review() {
        screen(StudyOptions.eyeLabel(eye));
        int count = 0;
        for (Photo p : photos) if (p != null && p.issue == null) count++;
        boolean duplicate = count == 2 && java.util.Arrays.equals(photos[0].jpeg, photos[1].jpeg);
        if (duplicate) count--;
        label(getString(R.string.progress_views, count), 16, TEAL);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(2);
        progress.setProgress(count);
        page.addView(progress, -1, dp(12));
        note(R.string.same_eye);
        boolean ready = true;
        for (int i = 0; i < 2; ++i) {
            int index = i;
            label(getString(i == 0 ? R.string.front : R.string.side), 20, TEAL);
            note(i == 0 ? R.string.cam_front : R.string.cam_side);
            Photo photo = photos[i];
            if (photo != null) {
                ImageView preview = new ImageView(this);
                preview.setImageBitmap(photo.preview);
                preview.setContentDescription(getString(i == 0 ? R.string.front : R.string.side));
                page.addView(preview, -1, dp(155));
                note(i == 1 && duplicate ? R.string.retry_duplicate :
                        photo.issue == null ? R.string.local_pass : photo.issue);
            }
            ready &= photo != null && photo.issue == null;
            button(photo != null ? R.string.replace : gallery ? R.string.pick : R.string.capture, () -> {
                viewIndex = index;
                try {
                    if (gallery) picker.launch("image/*");
                    else camera.launch(new Intent(this, CameraActivity.class).putExtra("side", index == 1));
                } catch (ActivityNotFoundException e) { note(R.string.bad_image); }
            });
        }
        if (ready && !duplicate) {
            button(R.string.finish_check, this::offlineResult);
            button(R.string.online_optional, this::confirm);
        }
        button(R.string.cancel, this::home);
    }

    private void offlineResult() {
        try {
            Report report = Report.offline(eye);
            clear();
            screen(R.string.offline_title);
            render(report);
            button(R.string.remember, () -> save(report));
            button(R.string.another_eye, () -> consent(gallery));
            button(R.string.home_button, this::home);
            note(R.string.disclaimer);
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void load(Uri uri, File file) {
        waitFor(R.string.processing);
        worker.execute(() -> {
            Photo photo = null;
            try {
                if (file != null) photo = Photo.read(new FileInputStream(file));
                else if ("content".equals(uri.getScheme()))
                    photo = Photo.read(getContentResolver().openInputStream(uri));
            } catch (IOException | RuntimeException ignored) {
                // Do not log file paths or content URIs.
            } finally {
                if (file != null) file.delete();
            }
            Photo result = photo;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                photos[viewIndex] = result;
                review();
                if (result == null) Toast.makeText(this, R.string.bad_image, Toast.LENGTH_LONG).show();
            });
        });
    }

    private void waitFor(int title) {
        busy = true;
        screen(title);
        page.addView(new ProgressBar(this));
    }

    private EditText field(int hint, String initial, int type) {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | type);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setSaveEnabled(false);
        input.setHint(hint);
        input.setText(initial);
        page.addView(input);
        return input;
    }

    private String address() { return prefs.getString("endpoint", ""); }

    private void settings() {
        screen(R.string.settings);
        note(R.string.trust);
        EditText endpoint = field(R.string.endpoint, address(), InputType.TYPE_TEXT_VARIATION_URI);
        EditText secret = field(R.string.token, token, InputType.TYPE_TEXT_VARIATION_PASSWORD);
        button(R.string.save, () -> {
            String url = endpoint.getText().toString().trim();
            String key = secret.getText().toString().trim();
            if (!Service.configured(url, key)) {
                Toast.makeText(this, R.string.invalid, Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("endpoint", url).apply();
            token = key;
            if (eye == null) home();
            else confirm();
        });
        button(R.string.cancel, this::home);
    }

    private void confirm() {
        if (!Service.configured(address(), token)) { settings(); return; }
        screen(R.string.confirm);
        note(StudyOptions.eyeLabel(eye));
        note(R.string.send_info);
        label(address(), 17, TEAL);
        note(R.string.disclaimer);
        button(R.string.send, this::send);
        button(R.string.review, this::review);
        button(R.string.settings, this::settings);
        button(R.string.cancel, this::home);
    }

    private void send() {
        String selected = eye, url = address(), key = token;
        byte[] front = photos[0].jpeg, side = photos[1].jpeg;
        clear();
        waitFor(R.string.sending);
        worker.execute(() -> {
            Report report = null;
            int error = R.string.network;
            try {
                report = new Report(Service.send(url, key, selected, front, side), selected);
            } catch (SecurityException e) { error = R.string.access; }
            catch (JSONException | IllegalArgumentException e) { error = R.string.bad_response; }
            catch (IOException ignored) { }
            Report result = report;
            int problem = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                screen(R.string.results);
                if (result == null) {
                    note(StudyOptions.eyeLabel(selected));
                    note(problem);
                    button(R.string.settings, this::settings);
                } else {
                    render(result);
                    button(R.string.remember, () -> save(result));
                }
                note(R.string.disclaimer);
                button(R.string.home_button, this::home);
            });
        });
    }

    private void render(Report report) {
        JSONObject data = report.data;
        label(getString(StudyOptions.eyeLabel(data.optString("eye"))), 20, TEAL);
        note(report.status);
        if (report.status == R.string.offline_done) {
            for (int view : new int[]{R.string.front, R.string.side}) {
                label("✓  " + getString(view), 19, TEAL);
                note(R.string.local_pass);
            }
            note(R.string.local_limits);
            return;
        }
        try {
            for (String view : new String[]{"front_quality","side_quality"}) {
                label(getString(view.equals("front_quality") ? R.string.front : R.string.side)
                        + ": " + getString(Report.qualityLabel(data.getString(view))), 17, INK);
                int reason = Report.reasonLabel(data.optString(view.replace("_quality", "_reason"), ""));
                if (reason != 0) note(reason);
            }
        } catch (JSONException impossible) { throw new IllegalStateException(); }
        if (data.has("acd_mm")) label(getString(R.string.depth, data.optDouble("acd_mm")), 23, TEAL);
        if (data.has("confidence")) label(getString(R.string.confidence, data.optDouble("confidence")*100), 17, INK);
        label(getString(R.string.version, data.optString("model_version", getString(R.string.none))), 17, INK);
    }

    private JSONArray entries() {
        try { return new JSONArray(prefs.getString("reports", "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    private void save(Report report) {
        JSONArray all = entries();
        try { report.data.put("time", System.currentTimeMillis()); }
        catch (JSONException impossible) { return; }
        all.put(report.data);
        if (all.length() > 50) all.remove(0);
        prefs.edit().putString("reports", all.toString()).apply();
        history();
    }

    private void history() {
        screen(R.string.history);
        note(R.string.disclaimer);
        button(R.string.home_button, this::home);
        JSONArray all = entries();
        if (all.length() == 0) note(R.string.empty);
        else button(R.string.erase, () -> new AlertDialog.Builder(this).setMessage(R.string.erase)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    prefs.edit().remove("reports").apply();
                    history();
                }).show());
        for (int i = all.length()-1; i >= 0; --i) {
            try {
                JSONObject row = all.getJSONObject(i);
                Report report = "offline".equals(row.optString("status"))
                        ? Report.offline(row.getString("eye")) : new Report(row, row.getString("eye"));
                label(DateFormat.getDateTimeInstance().format(new Date(row.getLong("time"))), 16, INK);
                render(report);
            } catch (JSONException ignored) { note(R.string.bad_response); }
        }
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        clear();
        token = "";
        super.onDestroy();
    }
}
