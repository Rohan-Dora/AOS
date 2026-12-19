/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.twoyi.ui.AosHomeActivity;
import io.twoyi.ui.SelectAppActivity;
import io.twoyi.ui.SettingsActivity;
import io.twoyi.utils.AppKV;
import io.twoyi.utils.LogEvents;
import io.twoyi.utils.NavUtils;
import io.twoyi.utils.RomManager;
import io.twoyi.utils.UIHelper;

/**
 * Full-screen AOS Android 8.1 virtual phone renderer with animated boot screen
 * and draggable VMOS-style floating quick-action dock.
 */
public class Render2Activity extends Activity implements View.OnTouchListener {

    private static final String TAG = "AOS-Render";

    private SurfaceView mSurfaceView;
    private ViewGroup mRootView;
    private View mLoadingLayout;
    private TextView mLoadingText;
    private View mBootLogView;
    private ImageView mBootLogToggleIcon;
    private View mBootRingOuter;
    private View mBootRingInner;
    private View mBootLogo;
    private View mFloatingPill;
    private View mFloatingOverlay;
    private View mFloatingPanel;

    private AnimatorSet mBootAnimator;
    private boolean mBootLogVisible = false;
    private boolean mBootFinished = false;
    private final AtomicBoolean mIsExtracting = new AtomicBoolean(false);

    private final SurfaceHolder.Callback mSurfaceCallback = new SurfaceHolder.Callback() {
        @Override
        public void surfaceCreated(@NonNull SurfaceHolder holder) {
            Surface surface = holder.getSurface();
            WindowManager windowManager = getWindowManager();
            Display defaultDisplay = windowManager.getDefaultDisplay();
            DisplayMetrics displayMetrics = new DisplayMetrics();
            defaultDisplay.getRealMetrics(displayMetrics);

            float xdpi = displayMetrics.xdpi;
            float ydpi = displayMetrics.ydpi;

            Renderer.init(surface, RomManager.getLoaderPath(getApplicationContext()), xdpi, ydpi, (int) getBestFps());
            Log.i(TAG, "surfaceCreated");
        }

        @Override
        public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
            Surface surface = holder.getSurface();
            Renderer.resetWindow(surface, 0, 0, mSurfaceView.getWidth(), mSurfaceView.getHeight());
            Log.i(TAG, "surfaceChanged: " + mSurfaceView.getWidth() + "x" + mSurfaceView.getHeight());
        }

        @Override
        public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
            Renderer.removeWindow(holder.getSurface());
            Log.i(TAG, "surfaceDestroyed");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        boolean started = TwoyiStatusManager.getInstance().isStarted();
        Log.i(TAG, "onCreate isStarted: " + started);

        if (started) {
            finish();
            RomManager.reboot(this);
            return;
        }

        TwoyiStatusManager.getInstance().reset();
        NavUtils.hideNavigation(getWindow());

        super.onCreate(savedInstanceState);
        setContentView(R.layout.ac_render);

        mRootView = findViewById(R.id.root);
        mLoadingLayout = findViewById(R.id.loadingLayout);
        mLoadingText = findViewById(R.id.loadingText);
        mBootLogView = findViewById(R.id.bootlog);
        mBootLogToggleIcon = findViewById(R.id.bootLogToggleIcon);
        mBootRingOuter = findViewById(R.id.bootRingOuter);
        mBootRingInner = findViewById(R.id.bootRingInner);
        mBootLogo = findViewById(R.id.bootLogo);
        mFloatingPill = findViewById(R.id.floatingDockPill);
        mFloatingOverlay = findViewById(R.id.floatingDockOverlay);
        mFloatingPanel = findViewById(R.id.floatingDockPanel);

        mSurfaceView = new SurfaceView(this);
        mSurfaceView.getHolder().addCallback(mSurfaceCallback);
        mSurfaceView.setOnTouchListener(this);

        mLoadingLayout.setVisibility(View.VISIBLE);
        setupBootControls();
        setupFloatingDock();
        startBootAnimations();

        UITips.checkForAndroid12(this, this::bootSystem);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        NavUtils.hideNavigation(getWindow());
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        finish();
        RomManager.reboot(this);
    }

    @Override
    protected void onDestroy() {
        stopBootAnimations();
        super.onDestroy();
    }

    private void setupBootControls() {
        View btnToggle = findViewById(R.id.btnToggleBootLog);
        UIHelper.attachPressScale(btnToggle);
        btnToggle.setOnClickListener(v -> {
            mBootLogVisible = !mBootLogVisible;
            mBootLogView.setVisibility(mBootLogVisible ? View.VISIBLE : View.INVISIBLE);
            mBootLogToggleIcon.setImageResource(mBootLogVisible ? R.drawable.ic_ph_eye_slash_bold : R.drawable.ic_ph_eye_bold);
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupFloatingDock() {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        final float[] downX = new float[1];
        final float[] downY = new float[1];
        final float[] startX = new float[1];
        final float[] startY = new float[1];
        final boolean[] dragging = new boolean[1];

        mFloatingPill.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX[0] = event.getRawX();
                    downY[0] = event.getRawY();
                    startX[0] = v.getX();
                    startY[0] = v.getY();
                    dragging[0] = false;
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downX[0];
                    float dy = event.getRawY() - downY[0];
                    if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                        dragging[0] = true;
                    }
                    if (dragging[0]) {
                        int parentW = mRootView.getWidth();
                        int parentH = mRootView.getHeight();
                        float nx = Math.max(0f, Math.min(parentW - v.getWidth(), startX[0] + dx));
                        float ny = Math.max(UIHelper.dpToPx(this, 24), Math.min(parentH - v.getHeight() - UIHelper.dpToPx(this, 24), startY[0] + dy));
                        v.setX(nx);
                        v.setY(ny);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new OvershootInterpolator(1.5f)).start();
                    if (!dragging[0]) {
                        openDockPanel();
                    } else {
                        // Snap to nearest horizontal edge
                        int parentW = mRootView.getWidth();
                        int margin = UIHelper.dpToPx(this, 10);
                        float targetX = (v.getX() + v.getWidth() / 2f < parentW / 2f)
                                ? margin
                                : parentW - v.getWidth() - margin;
                        v.animate().x(targetX).setDuration(240).setInterpolator(new OvershootInterpolator(1.1f)).start();
                    }
                    return true;
            }
            return false;
        });

        mFloatingOverlay.setOnClickListener(v -> closeDockPanel());
        findViewById(R.id.dockClose).setOnClickListener(v -> closeDockPanel());

        View dockHome = findViewById(R.id.dockHome);
        View dockBack = findViewById(R.id.dockBack);
        View dockImport = findViewById(R.id.dockImport);
        View dockSettings = findViewById(R.id.dockSettings);
        View dockReboot = findViewById(R.id.dockReboot);
        View dockShutdown = findViewById(R.id.dockShutdown);

        UIHelper.attachPressScale(dockHome);
        UIHelper.attachPressScale(dockBack);
        UIHelper.attachPressScale(dockImport);
        UIHelper.attachPressScale(dockSettings);
        UIHelper.attachPressScale(dockReboot);
        UIHelper.attachPressScale(dockShutdown);

        dockHome.setOnClickListener(v -> {
            closeDockPanel();
            Intent intent = new Intent(this, AosHomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(intent);
            overridePendingTransition(R.anim.aos_slide_in_left, R.anim.aos_slide_out_right);
        });

        dockBack.setOnClickListener(v -> {
            closeDockPanel();
            Renderer.sendKeycode(KeyEvent.KEYCODE_BACK);
        });

        dockImport.setOnClickListener(v -> {
            closeDockPanel();
            UIHelper.startActivity(this, SelectAppActivity.class);
        });

        dockSettings.setOnClickListener(v -> {
            closeDockPanel();
            UIHelper.startActivity(this, SettingsActivity.class);
        });

        dockReboot.setOnClickListener(v -> {
            closeDockPanel();
            finishAndRemoveTask();
            RomManager.reboot(this);
        });

        dockShutdown.setOnClickListener(v -> {
            closeDockPanel();
            finishAffinity();
            RomManager.shutdown(this);
        });
    }

    private void openDockPanel() {
        mFloatingOverlay.setAlpha(0f);
        mFloatingOverlay.setVisibility(View.VISIBLE);
        mFloatingOverlay.animate().alpha(1f).setDuration(180).start();

        mFloatingPanel.setScaleX(0.86f);
        mFloatingPanel.setScaleY(0.86f);
        mFloatingPanel.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240)
                .setInterpolator(new OvershootInterpolator(1.25f))
                .start();
    }

    private void closeDockPanel() {
        mFloatingOverlay.animate()
                .alpha(0f)
                .setDuration(150)
                .withEndAction(() -> mFloatingOverlay.setVisibility(View.GONE))
                .start();
    }

    private void startBootAnimations() {
        ObjectAnimator outer = ObjectAnimator.ofPropertyValuesHolder(
                mBootRingOuter,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.12f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.12f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 0.14f)
        );
        outer.setDuration(1600);
        outer.setRepeatCount(ValueAnimator.INFINITE);
        outer.setRepeatMode(ValueAnimator.REVERSE);

        ObjectAnimator inner = ObjectAnimator.ofPropertyValuesHolder(
                mBootRingInner,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.04f, 0.92f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.04f, 0.92f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0.85f, 0.35f)
        );
        inner.setDuration(1200);
        inner.setRepeatCount(ValueAnimator.INFINITE);
        inner.setRepeatMode(ValueAnimator.REVERSE);

        ObjectAnimator logo = ObjectAnimator.ofPropertyValuesHolder(
                mBootLogo,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.05f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.05f)
        );
        logo.setDuration(1400);
        logo.setRepeatCount(ValueAnimator.INFINITE);
        logo.setRepeatMode(ValueAnimator.REVERSE);

        mBootAnimator = new AnimatorSet();
        mBootAnimator.playTogether(outer, inner, logo);
        mBootAnimator.start();
    }

    private void stopBootAnimations() {
        if (mBootAnimator != null) {
            mBootAnimator.cancel();
            mBootAnimator = null;
        }
    }

    private void bootSystem() {
        boolean romExist = RomManager.romExist(this);
        boolean factoryRomUpdated = RomManager.needsUpgrade(this);
        boolean forceInstall = AppKV.getBooleanConfig(getApplicationContext(), AppKV.FORCE_ROM_BE_RE_INSTALL, false);
        boolean use3rdRom = AppKV.getBooleanConfig(getApplicationContext(), AppKV.SHOULD_USE_THIRD_PARTY_ROM, false);

        boolean shouldExtractRom = !romExist || forceInstall || (!use3rdRom && factoryRomUpdated);

        if (shouldExtractRom) {
            Log.i(TAG, "extracting Android 8.1 rom...");
            showTipsForFirstBoot();

            new Thread(() -> {
                mIsExtracting.set(true);
                RomManager.extractRootfs(getApplicationContext(), romExist, factoryRomUpdated, forceInstall, use3rdRom);
                mIsExtracting.set(false);

                RomManager.initRootfs(getApplicationContext());

                runOnUiThread(() -> {
                    mRootView.addView(mSurfaceView, 0);
                    showBootingProcedure();
                });
            }, "aos-extract-rom").start();
        } else {
            RomManager.applyDisplayDensity(getApplicationContext());
            mRootView.addView(mSurfaceView, 0);
            showBootingProcedure();
        }
    }

    private void showTipsForFirstBoot() {
        mLoadingText.setText(R.string.extracting_tips);
        mRootView.postDelayed(() -> {
            if (mIsExtracting.get()) {
                mLoadingText.setText(R.string.first_boot_tips);
            }
        }, 5000);
        mRootView.postDelayed(() -> {
            if (mIsExtracting.get()) {
                mLoadingText.setText(R.string.first_boot_tips2);
            }
        }, 12 * 1000);
        mRootView.postDelayed(() -> {
            if (mIsExtracting.get()) {
                mLoadingText.setText(R.string.first_boot_tips3);
            }
        }, 20 * 1000);
    }

    private void showBootingProcedure() {
        mLoadingText.setText(R.string.booting_tips);

        new Thread(() -> {
            boolean success = false;
            try {
                success = TwoyiStatusManager.getInstance().waitBoot(45, TimeUnit.SECONDS);
            } catch (Throwable ignored) {
            }

            if (!success) {
                LogEvents.trackBootFailure(getApplicationContext());
                runOnUiThread(() -> Toast.makeText(getApplicationContext(), R.string.boot_failed, Toast.LENGTH_LONG).show());
                SystemClock.sleep(2500);
                finish();
                return;
            }

            runOnUiThread(() -> {
                mBootFinished = true;
                stopBootAnimations();
                mLoadingLayout.animate()
                        .alpha(0f)
                        .setDuration(320)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> mLoadingLayout.setVisibility(View.GONE))
                        .start();

                mFloatingPill.setAlpha(0f);
                mFloatingPill.setScaleX(0.6f);
                mFloatingPill.setScaleY(0.6f);
                mFloatingPill.setVisibility(View.VISIBLE);
                mFloatingPill.animate()
                        .alpha(0.92f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(250)
                        .setDuration(260)
                        .setInterpolator(new OvershootInterpolator(1.3f))
                        .start();
            });
        }, "aos-waiting-boot").start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            NavUtils.hideNavigation(getWindow());
        }
        TwoyiStatusManager.getInstance().updateVisibility(hasFocus);
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        Renderer.handleTouch(event);
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            // Leave host volume keys functional
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (mFloatingOverlay.getVisibility() == View.VISIBLE) {
            closeDockPanel();
            return;
        }
        if (mBootFinished) {
            Renderer.sendKeycode(KeyEvent.KEYCODE_BACK);
        } else {
            super.onBackPressed();
        }
    }

    private float getBestFps() {
        int configured = AppKV.getIntConfig(this, AppKV.VIRTUAL_FPS, 60);
        if (configured < 24 || configured > 120) {
            configured = 60;
        }
        Log.i(TAG, "target fps: " + configured);
        return configured;
    }
}
