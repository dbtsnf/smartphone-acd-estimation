package org.acd.study;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.core.content.ContextCompat;

public final class CameraActivity extends AppCompatActivity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Executor main = command -> runOnUiThread(command);
    private PreviewView view;
    private TextView status;
    private Button torch, shutter;
    private Camera camera;
    private ImageCapture capture;
    private boolean active, saving;
    private long readyAt;
    private int[] previous;
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> handlePermission(granted, true));

    private void handlePermission(boolean granted, boolean receivedResult) {
        switch (CameraPermission.decide(granted, receivedResult)) {
            case START -> startCamera();
            case REQUEST -> permission.launch(Manifest.permission.CAMERA);
            case DENIED -> {
                status.setText(R.string.cam_permission);
                shutter.setText(R.string.cam_retry);
                shutter.setEnabled(true);
                shutter.setOnClickListener(v -> recreate());
            }
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);
        TextView guide = label();
        guide.setText(getIntent().getBooleanExtra("side", false)
                ? R.string.cam_side : R.string.cam_front);
        root.addView(guide);
        view = new PreviewView(this);
        view.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        root.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));
        status = label();
        status.setText(R.string.cam_wait);
        root.addView(status);
        TextView safety = label();
        safety.setTextSize(14);
        safety.setText(R.string.cam_safety);
        root.addView(safety);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        Button cancel = new Button(this);
        cancel.setText(android.R.string.cancel);
        cancel.setOnClickListener(v -> finish());
        controls.addView(cancel);
        torch = new Button(this);
        torch.setText(R.string.cam_light);
        torch.setEnabled(false);
        torch.setOnClickListener(v -> {
            readyAt = 0;
            camera.getCameraControl().enableTorch(!torch.isSelected());
            if (!torch.isSelected()) torch.postDelayed(
                    () -> camera.getCameraControl().enableTorch(false), 5000);
        });
        controls.addView(torch);
        shutter = new Button(this);
        shutter.setText(R.string.cam_take);
        shutter.setEnabled(false);
        shutter.setOnClickListener(v -> take());
        controls.addView(shutter);
        root.addView(controls);
        setContentView(root);
        handlePermission(checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED, false);
    }

    private TextView label() {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setPadding(24, 24, 24, 24);
        return t;
    }

    private void startCamera() {
        var future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (isDestroyed() || isFinishing()) return;
            try {
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(view.getSurfaceProvider());
                capture = new ImageCapture.Builder().setFlashMode(ImageCapture.FLASH_MODE_OFF).build();
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(worker, this::analyze);
                camera = future.get().bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, capture, analysis);
                torch.setEnabled(camera.getCameraInfo().hasFlashUnit());
                camera.getCameraInfo().getTorchState().observe(this, value -> {
                    torch.setSelected(value == TorchState.ON);
                    torch.setText(torch.isSelected() ? R.string.cam_off : R.string.cam_light);
                });
                view.setOnTouchListener((v, e) -> {
                    if (e.getAction() == MotionEvent.ACTION_UP && !saving) {
                        readyAt = 0;
                        var point = view.getMeteringPointFactory().createPoint(e.getX(), e.getY());
                        camera.getCameraControl().startFocusAndMetering(
                                new FocusMeteringAction.Builder(point).build());
                        v.performClick();
                    }
                    return true;
                });
            } catch (Exception unavailable) {
                status.setText(R.string.cam_error);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private volatile long nextFrame;
    private void analyze(ImageProxy image) {
        try {
            long now = SystemClock.elapsedRealtime();
            if (now < nextFrame) return;
            nextFrame = now + 200;
            var plane = image.getPlanes()[0];
            ByteBuffer data = plane.getBuffer();
            int step = Math.max(1, Math.max(image.getWidth(), image.getHeight()) / 480);
            int w = image.getWidth() / step, h = image.getHeight() / step;
            int[] pixels = new int[w * h];
            boolean comparable = previous != null && pixels.length == previous.length;
            long difference = 0;
            for (int i = 0; i < pixels.length; i++) {
                int offset = (i / w * plane.getRowStride() + i % w * plane.getPixelStride()) * step;
                pixels[i] = data.get(offset) & 255;
                if (comparable) difference += Math.abs(pixels[i] - previous[i]);
            }
            previous = pixels;
            Integer error = Quality.checkLuma(pixels, w, h);
            boolean steady = comparable && difference < 6L * pixels.length;
            main.execute(() -> {
                if (!active || saving || isFinishing()) return;
                shutter.setEnabled(true);
                if (error != null || !steady) {
                    readyAt = 0;
                    status.setText(error != null ? error : R.string.cam_hold);
                } else {
                    status.setText(R.string.cam_ready);
                    if (readyAt == 0) readyAt = now + 1500;
                    if (now >= readyAt) take();
                }
            });
        } finally {
            image.close();
        }
    }

    private void take() {
        if (!active || saving) return;
        File file;
        try {
            file = File.createTempFile("capture-", ".jpg", getCacheDir());
        } catch (IOException failure) {
            failed();
            return;
        }
        saving = true;
        shutter.setEnabled(false);
        torch.setEnabled(false);
        status.setText(R.string.cam_saving);
        capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),
                ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                    @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                        if (isFinishing() || isDestroyed()) {
                            file.delete();
                            return;
                        }
                        setResult(RESULT_OK, new Intent().putExtra("path", file.getAbsolutePath()));
                        finish();
                    }
                    @Override public void onError(ImageCaptureException error) {
                        file.delete();
                        failed();
                    }
                });
    }

    private void failed() {
        saving = false;
        readyAt = 0;
        torch.setEnabled(camera.getCameraInfo().hasFlashUnit());
        status.setText(R.string.cam_error);
        nextFrame = SystemClock.elapsedRealtime() + 2500;
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
    }

    @Override protected void onPause() {
        active = false;
        readyAt = 0;
        if (camera != null) camera.getCameraControl().enableTorch(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
