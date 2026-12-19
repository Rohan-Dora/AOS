/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

import io.twoyi.R;
import io.twoyi.Render2Activity;
import io.twoyi.TwoyiStatusManager;
import io.twoyi.utils.AppKV;
import io.twoyi.utils.RomManager;
import io.twoyi.utils.UIHelper;

/**
 * AOS modern VMOS-style Control Hub (launcher activity).
 */
public class AosHomeActivity extends AppCompatActivity {

    private View mStatusDot;
    private LinearLayout mStatusPill;
    private TextView mStatusText;
    private TextView mRomStateText;
    private TextView mHeroFpsText;
    private TextView mHeroDpiText;
    private TextView mHeroStorageText;
    private TextView mBootBtnLabel;
    private TextView mHostDeviceText;
    private TextView mHostArchBadge;
    private TextView mHostRamText;
    private View mBannerAndroid12;
    private View mPreviewMark;

    private ObjectAnimator mDotPulse;
    private ObjectAnimator mMarkPulse;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_aos_home);

        mStatusDot = findViewById(R.id.statusDot);
        mStatusPill = findViewById(R.id.statusPill);
        mStatusText = findViewById(R.id.statusText);
        mRomStateText = findViewById(R.id.romStateText);
        mHeroFpsText = findViewById(R.id.heroFpsText);
        mHeroDpiText = findViewById(R.id.heroDpiText);
        mHeroStorageText = findViewById(R.id.heroStorageText);
        mBootBtnLabel = findViewById(R.id.btnBootVmLabel);
        mHostDeviceText = findViewById(R.id.hostDeviceText);
        mHostArchBadge = findViewById(R.id.hostArchBadge);
        mHostRamText = findViewById(R.id.hostRamText);
        mBannerAndroid12 = findViewById(R.id.bannerAndroid12);
        mPreviewMark = findViewById(R.id.previewMark);

        bindActions();
        playEntranceAnimations();
        startAmbientAnimations();
        refreshDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
    }

    @Override
    protected void onDestroy() {
        if (mDotPulse != null) {
            mDotPulse.cancel();
        }
        if (mMarkPulse != null) {
            mMarkPulse.cancel();
        }
        super.onDestroy();
    }

    private void bindActions() {
        View btnBoot = findViewById(R.id.btnBootVm);
        View btnHeaderSettings = findViewById(R.id.btnHeaderSettings);
        View cardImport = findViewById(R.id.cardImportApp);
        View cardFiles = findViewById(R.id.cardFileManager);
        View cardSpecs = findViewById(R.id.cardSpecs);
        View cardSettings = findViewById(R.id.cardSettings);
        View footerAbout = findViewById(R.id.footerAboutLink);

        UIHelper.attachPressScale(btnBoot);
        UIHelper.attachPressScale(btnHeaderSettings);
        UIHelper.attachPressScale(cardImport);
        UIHelper.attachPressScale(cardFiles);
        UIHelper.attachPressScale(cardSpecs);
        UIHelper.attachPressScale(cardSettings);

        btnBoot.setOnClickListener(v -> {
            Intent intent = new Intent(this, Render2Activity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(intent);
            overridePendingTransition(R.anim.aos_slide_in_right, R.anim.aos_slide_out_left);
        });

        btnHeaderSettings.setOnClickListener(v -> UIHelper.startActivity(this, SettingsActivity.class));
        cardSettings.setOnClickListener(v -> UIHelper.startActivity(this, SettingsActivity.class));
        cardImport.setOnClickListener(v -> UIHelper.startActivity(this, SelectAppActivity.class));

        cardFiles.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setType(DocumentsContract.Document.MIME_TYPE_DIR);
                startActivity(intent);
            } catch (Throwable t) {
                Toast.makeText(this, "No file manager app found", Toast.LENGTH_SHORT).show();
            }
        });

        cardSpecs.setOnClickListener(v -> UIHelper.showSpecsDialog(this, this::refreshDashboard));
        footerAbout.setOnClickListener(v -> UIHelper.startActivity(this, AboutActivity.class));
    }

    private void refreshDashboard() {
        boolean started = TwoyiStatusManager.getInstance().isStarted();
        boolean romExists = RomManager.romExist(this);

        if (started) {
            mStatusPill.setBackgroundResource(R.drawable.bg_status_pill_cyan);
            mStatusDot.setBackgroundResource(R.drawable.dot_status_cyan);
            mStatusText.setText(R.string.aos_status_running);
            mStatusText.setTextColor(getResources().getColor(R.color.aos_cyan));
            mBootBtnLabel.setText(R.string.aos_resume_btn);
        } else if (romExists) {
            mStatusPill.setBackgroundResource(R.drawable.bg_status_pill_green);
            mStatusDot.setBackgroundResource(R.drawable.dot_status_emerald);
            mStatusText.setText(R.string.aos_status_ready);
            mStatusText.setTextColor(getResources().getColor(R.color.aos_emerald));
            mBootBtnLabel.setText(R.string.aos_boot_btn);
        } else {
            mStatusPill.setBackgroundResource(R.drawable.bg_status_pill_amber);
            mStatusDot.setBackgroundResource(R.drawable.dot_status_amber);
            mStatusText.setText(R.string.aos_status_setup);
            mStatusText.setTextColor(getResources().getColor(R.color.aos_amber));
            mBootBtnLabel.setText(R.string.aos_boot_btn);
        }

        if (romExists) {
            RomManager.RomInfo info = RomManager.getCurrentRomInfo(this);
            String ver = (info.version != null && !"unknown".equals(info.version)) ? info.version : "8.1";
            mRomStateText.setText(getString(R.string.aos_rom_initialized, ver));
        } else {
            mRomStateText.setText(R.string.aos_rom_pending);
        }

        int fps = AppKV.getIntConfig(this, AppKV.VIRTUAL_FPS, 60);
        int dpi = AppKV.getIntConfig(this, AppKV.VIRTUAL_DPI, 0);
        mHeroFpsText.setText(fps + " FPS");
        mHeroDpiText.setText(dpi > 0 ? dpi + " DPI" : "AUTO DPI");

        mHeroStorageText.setText(getString(R.string.aos_storage_fmt, getFreeStorageString()));

        boolean is64 = Build.SUPPORTED_64_BIT_ABIS.length > 0;
        mHostDeviceText.setText("Android " + Build.VERSION.RELEASE + " · " + Build.MODEL);
        mHostArchBadge.setText(is64 ? "ARM64" : "32-BIT");
        mHostRamText.setText(getHostRamString());

        mBannerAndroid12.setVisibility(Build.VERSION.SDK_INT >= 31 ? View.VISIBLE : View.GONE);
    }

    private String getFreeStorageString() {
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            long bytes = stat.getAvailableBytes();
            double gb = bytes / (1024.0 * 1024.0 * 1024.0);
            if (gb >= 1.0) {
                return String.format(Locale.US, "%.1f GB", gb);
            }
            return String.format(Locale.US, "%d MB", bytes / (1024L * 1024L));
        } catch (Throwable ignored) {
            return "--";
        }
    }

    private String getHostRamString() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                double gb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                return String.format(Locale.US, "%.1f GB Host", gb);
            }
        } catch (Throwable ignored) {
        }
        return "-- GB Host";
    }

    private void playEntranceAnimations() {
        View[] sections = new View[]{
                findViewById(R.id.headerBar),
                findViewById(R.id.heroCard),
                findViewById(R.id.actionsRow1),
                findViewById(R.id.actionsRow2),
                findViewById(R.id.hostInfoCard)
        };
        DecelerateInterpolator interp = new DecelerateInterpolator(1.6f);
        for (int i = 0; i < sections.length; i++) {
            View v = sections[i];
            if (v == null) {
                continue;
            }
            v.setAlpha(0f);
            v.setTranslationY(UIHelper.dpToPx(this, 20));
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 55L)
                    .setDuration(360L)
                    .setInterpolator(interp)
                    .start();
        }
    }

    private void startAmbientAnimations() {
        mDotPulse = ObjectAnimator.ofPropertyValuesHolder(
                mStatusDot,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.8f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.8f)
        );
        mDotPulse.setDuration(1100);
        mDotPulse.setRepeatCount(ValueAnimator.INFINITE);
        mDotPulse.setRepeatMode(ValueAnimator.REVERSE);
        mDotPulse.start();

        mMarkPulse = ObjectAnimator.ofPropertyValuesHolder(
                mPreviewMark,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.07f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.07f)
        );
        mMarkPulse.setDuration(1800);
        mMarkPulse.setRepeatCount(ValueAnimator.INFINITE);
        mMarkPulse.setRepeatMode(ValueAnimator.REVERSE);
        mMarkPulse.start();
    }
}
