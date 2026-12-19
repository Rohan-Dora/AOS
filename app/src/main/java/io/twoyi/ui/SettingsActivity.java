/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi.ui;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.util.Pair;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;

import io.twoyi.R;
import io.twoyi.utils.AppKV;
import io.twoyi.utils.LogEvents;
import io.twoyi.utils.RomManager;
import io.twoyi.utils.UIHelper;

/**
 * Modern card-based Settings screen for AOS with Phosphor icons.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final int REQUEST_GET_FILE = 1000;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        View btnBack = findViewById(R.id.btnBack);
        UIHelper.attachPressScale(btnBack);
        btnBack.setOnClickListener(v -> finishWithAnim());

        View rImport = setupRow(R.id.rowImportApp, R.drawable.ic_ph_download_simple_bold,
                R.drawable.bg_icon_badge_cyan, R.color.aos_cyan,
                getString(R.string.settings_key_import_app),
                getString(R.string.settings_import_summary),
                () -> UIHelper.startActivity(this, SelectAppActivity.class));

        View rFiles = setupRow(R.id.rowFileManager, R.drawable.ic_ph_copy_bold,
                R.drawable.bg_icon_badge_indigo, R.color.aos_indigo,
                getString(R.string.settings_key_manage_files),
                getString(R.string.settings_export_summary),
                this::openFileManager);

        View rSpecs = setupRow(R.id.rowSpecs, R.drawable.ic_ph_sliders_bold,
                R.drawable.bg_icon_badge_emerald, R.color.aos_emerald,
                getString(R.string.settings_key_specs),
                getSpecsSummary(),
                () -> UIHelper.showSpecsDialog(this, this::updateSpecsRowSummary));

        View rReboot = setupRow(R.id.rowReboot, R.drawable.ic_ph_arrows_clockwise_bold,
                R.drawable.bg_icon_badge_cyan, R.color.aos_cyan,
                getString(R.string.settings_key_reboot),
                getString(R.string.settings_reboot_summary),
                () -> {
                    finishAndRemoveTask();
                    RomManager.reboot(this);
                });

        View rShutdown = setupRow(R.id.rowShutdown, R.drawable.ic_ph_stop_bold,
                R.drawable.bg_icon_badge_rose, R.color.aos_rose,
                getString(R.string.settings_key_shutdown),
                getString(R.string.settings_shutdown_summary),
                () -> {
                    finishAffinity();
                    RomManager.shutdown(this);
                });

        View rReplace = setupRow(R.id.rowReplaceRom, R.drawable.ic_ph_upload_simple_bold,
                R.drawable.bg_icon_badge_amber, R.color.aos_amber,
                getString(R.string.settings_key_replace_rom),
                getString(R.string.settings_replace_rom_summary),
                this::pickCustomRom);

        View rReset = setupRow(R.id.rowFactoryReset, R.drawable.ic_ph_trash_bold,
                R.drawable.bg_icon_badge_rose, R.color.aos_rose,
                getString(R.string.settings_key_factory_reset),
                getString(R.string.settings_factory_reset_summary),
                this::confirmFactoryReset);

        View rLog = setupRow(R.id.rowSendLog, R.drawable.ic_ph_share_network_bold,
                R.drawable.bg_icon_badge_indigo, R.color.aos_indigo,
                getString(R.string.settings_key_sendlog),
                getString(R.string.settings_sendlog_summary),
                this::exportDiagnostics);

        View rAbout = setupRow(R.id.rowAbout, R.drawable.ic_ph_info_bold,
                R.drawable.bg_icon_badge_emerald, R.color.aos_emerald,
                getString(R.string.settings_key_about),
                getString(R.string.settings_about_summary),
                () -> UIHelper.startActivity(this, AboutActivity.class));

        animateRows(rImport, rFiles, rSpecs, rReboot, rShutdown, rReplace, rReset, rLog, rAbout);
    }

    @Override
    public void onBackPressed() {
        finishWithAnim();
    }

    private void finishWithAnim() {
        finish();
        overridePendingTransition(R.anim.aos_slide_in_left, R.anim.aos_slide_out_right);
    }

    private View setupRow(int rowId, @DrawableRes int iconRes, @DrawableRes int badgeBg,
                          @ColorRes int iconColor, String title, String summary, Runnable onClick) {
        View row = findViewById(rowId);
        ImageView icon = row.findViewById(R.id.settingIcon);
        TextView titleView = row.findViewById(R.id.settingTitle);
        TextView summaryView = row.findViewById(R.id.settingSummary);

        icon.setImageResource(iconRes);
        icon.setBackgroundResource(badgeBg);
        icon.setImageTintList(ColorStateList.valueOf(getResources().getColor(iconColor)));
        titleView.setText(title);
        summaryView.setText(summary);

        UIHelper.attachPressScale(row);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private void animateRows(View... rows) {
        DecelerateInterpolator interp = new DecelerateInterpolator(1.5f);
        for (int i = 0; i < rows.length; i++) {
            View v = rows[i];
            v.setAlpha(0f);
            v.setTranslationY(UIHelper.dpToPx(this, 14));
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 35L)
                    .setDuration(280L)
                    .setInterpolator(interp)
                    .start();
        }
    }

    private String getSpecsSummary() {
        int fps = AppKV.getIntConfig(this, AppKV.VIRTUAL_FPS, 60);
        int dpi = AppKV.getIntConfig(this, AppKV.VIRTUAL_DPI, 0);
        return fps + " FPS · " + (dpi > 0 ? dpi + " DPI" : "Auto DPI");
    }

    private void updateSpecsRowSummary() {
        View row = findViewById(R.id.rowSpecs);
        TextView summary = row.findViewById(R.id.settingSummary);
        summary.setText(getSpecsSummary());
    }

    private void openFileManager() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setType(DocumentsContract.Document.MIME_TYPE_DIR);
            startActivity(intent);
        } catch (Throwable ignored) {
            Toast.makeText(this, "No file manager app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void pickCustomRom() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, REQUEST_GET_FILE);
        } catch (Throwable ignored) {
            Toast.makeText(this, "Unable to open file picker", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmFactoryReset() {
        UIHelper.getDialogBuilder(this)
                .setTitle(R.string.settings_key_factory_reset)
                .setMessage(R.string.factory_reset_confirm_message)
                .setPositiveButton(R.string.i_confirm_it, (dialog, which) -> {
                    AppKV.setBooleanConfig(this, AppKV.SHOULD_USE_THIRD_PARTY_ROM, false);
                    AppKV.setBooleanConfig(this, AppKV.FORCE_ROM_BE_RE_INSTALL, true);
                    dialog.dismiss();
                    RomManager.reboot(this);
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void exportDiagnostics() {
        byte[] bugreport = LogEvents.getBugreport(this);
        File tmpLog = new File(getCacheDir(), "aos-bugreport.zip");
        try {
            Files.write(tmpLog.toPath(), bugreport);
            Uri uri = FileProvider.getUriForFile(this, "io.twoyi.fileprovider", tmpLog);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.setDataAndType(uri, "application/zip");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, getString(R.string.settings_key_sendlog)));
        } catch (IOException e) {
            LogEvents.trackError(e);
            Toast.makeText(this, "Failed to export logs", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (!(requestCode == REQUEST_GET_FILE && resultCode == Activity.RESULT_OK && data != null)) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            return;
        }

        ProgressDialog dialog = UIHelper.getProgressDialog(this);
        dialog.setCancelable(false);
        dialog.show();

        UIHelper.defer().when(() -> {
            File rootfs3rd = RomManager.get3rdRootfsFile(this);
            ContentResolver contentResolver = getContentResolver();
            try (InputStream inputStream = contentResolver.openInputStream(uri);
                 OutputStream os = new FileOutputStream(rootfs3rd)) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = inputStream.read(buffer)) > 0) {
                    os.write(buffer, 0, count);
                }
            }
            RomManager.RomInfo romInfo = RomManager.getRomInfo(rootfs3rd);
            return Pair.create(rootfs3rd, romInfo);
        }).done(result -> {
            File rootfs3rd = result.first;
            RomManager.RomInfo romInfo = result.second;
            UIHelper.dismiss(dialog);

            if (romInfo.isValid()) {
                String author = romInfo.author;
                if ("weishu".equalsIgnoreCase(author) || "twoyi".equalsIgnoreCase(author)) {
                    Toast.makeText(this, R.string.replace_rom_unofficial_tips, Toast.LENGTH_SHORT).show();
                    rootfs3rd.delete();
                    return;
                }
                UIHelper.getDialogBuilder(this)
                        .setTitle(R.string.replace_rom_confirm_title)
                        .setMessage(getString(R.string.replace_rom_confirm_message, author, romInfo.version, romInfo.desc))
                        .setPositiveButton(R.string.i_confirm_it, (d1, w1) -> {
                            AppKV.setBooleanConfig(this, AppKV.SHOULD_USE_THIRD_PARTY_ROM, true);
                            AppKV.setBooleanConfig(this, AppKV.FORCE_ROM_BE_RE_INSTALL, true);
                            d1.dismiss();
                            RomManager.reboot(this);
                        })
                        .setNegativeButton(android.R.string.cancel, (d2, w2) -> d2.dismiss())
                        .show();
            } else {
                Toast.makeText(this, R.string.replace_rom_invalid, Toast.LENGTH_SHORT).show();
                rootfs3rd.delete();
            }
        }).fail(err -> runOnUiThread(() -> {
            Toast.makeText(this, getString(R.string.install_failed_reason, err.getMessage()), Toast.LENGTH_SHORT).show();
            UIHelper.dismiss(dialog);
        }));
    }
}
