/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi.utils;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.StringRes;

import org.jdeferred.android.AndroidDeferredManager;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.twoyi.R;

/**
 * Shared UI helpers and animations for AOS.
 */
public class UIHelper {
    private static final AndroidDeferredManager gDM = new AndroidDeferredManager();

    public static ExecutorService GLOBAL_EXECUTOR = Executors.newCachedThreadPool();

    public static AndroidDeferredManager defer() {
        return gDM;
    }

    public static void dismiss(Dialog dialog) {
        if (dialog == null) {
            return;
        }
        try {
            dialog.dismiss();
        } catch (Throwable ignored) {
        }
    }

    public static void show(Dialog dialog) {
        if (dialog == null) {
            return;
        }
        try {
            dialog.show();
        } catch (Throwable ignored) {
        }
    }

    public static AlertDialog.Builder getDialogBuilder(Context context) {
        return new AlertDialog.Builder(context, R.style.Theme_AOS_Dialog);
    }

    public static ProgressDialog getProgressDialog(Context context) {
        ProgressDialog dialog = new ProgressDialog(context, R.style.Theme_AOS_Dialog);
        dialog.setTitle(R.string.progress_dialog_title);
        dialog.setMessage(context.getString(R.string.progress_dialog_title));
        return dialog;
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attachPressScale(View view) {
        if (view == null) {
            return;
        }
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.96f)
                            .scaleY(0.96f)
                            .setDuration(90)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(220)
                            .setInterpolator(new OvershootInterpolator(1.6f))
                            .start();
                    break;
            }
            return false;
        });
    }

    public static void showSpecsDialog(Activity activity, Runnable onSaved) {
        if (activity == null) {
            return;
        }
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_vm_specs, null);
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.Theme_AOS_Dialog)
                .setView(view)
                .create();

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        final int[] selectedFps = {AppKV.getIntConfig(activity, AppKV.VIRTUAL_FPS, 60)};
        final int[] selectedDpi = {AppKV.getIntConfig(activity, AppKV.VIRTUAL_DPI, 0)};

        TextView fps30 = view.findViewById(R.id.fps30);
        TextView fps45 = view.findViewById(R.id.fps45);
        TextView fps60 = view.findViewById(R.id.fps60);

        TextView dpiAuto = view.findViewById(R.id.dpiAuto);
        TextView dpi320 = view.findViewById(R.id.dpi320);
        TextView dpi420 = view.findViewById(R.id.dpi420);
        TextView dpi480 = view.findViewById(R.id.dpi480);

        Runnable refreshChips = () -> {
            styleChip(activity, fps30, selectedFps[0] == 30);
            styleChip(activity, fps45, selectedFps[0] == 45);
            styleChip(activity, fps60, selectedFps[0] == 60);

            styleChip(activity, dpiAuto, selectedDpi[0] == 0);
            styleChip(activity, dpi320, selectedDpi[0] == 320);
            styleChip(activity, dpi420, selectedDpi[0] == 420);
            styleChip(activity, dpi480, selectedDpi[0] == 480);
        };

        fps30.setOnClickListener(v -> { selectedFps[0] = 30; refreshChips.run(); });
        fps45.setOnClickListener(v -> { selectedFps[0] = 45; refreshChips.run(); });
        fps60.setOnClickListener(v -> { selectedFps[0] = 60; refreshChips.run(); });

        dpiAuto.setOnClickListener(v -> { selectedDpi[0] = 0; refreshChips.run(); });
        dpi320.setOnClickListener(v -> { selectedDpi[0] = 320; refreshChips.run(); });
        dpi420.setOnClickListener(v -> { selectedDpi[0] = 420; refreshChips.run(); });
        dpi480.setOnClickListener(v -> { selectedDpi[0] = 480; refreshChips.run(); });

        refreshChips.run();

        View saveBtn = view.findViewById(R.id.btnSaveSpecs);
        attachPressScale(saveBtn);
        saveBtn.setOnClickListener(v -> {
            AppKV.setIntConfig(activity, AppKV.VIRTUAL_FPS, selectedFps[0]);
            AppKV.setIntConfig(activity, AppKV.VIRTUAL_DPI, selectedDpi[0]);
            RomManager.applyDisplayDensity(activity);
            Toast.makeText(activity, R.string.aos_specs_saved, Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            if (onSaved != null) {
                onSaved.run();
            }
        });

        show(dialog);
    }

    private static void styleChip(Context context, TextView chip, boolean selected) {
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chip.setTextColor(context.getResources().getColor(selected ? R.color.aos_cyan : R.color.aos_text_secondary));
    }

    public static void showPrivacy(Context context) {
        visitSite(context, "https://github.com/RD7890/AOS");
    }

    public static void showFAQ(Context context) {
        visitSite(context, "https://github.com/twoyi/twoyi#readme");
    }

    public static void goWebsite(Context context) {
        visitSite(context, "https://github.com/RD7890/AOS");
    }

    public static void goUpstream(Context context) {
        visitSite(context, "https://github.com/twoyi/twoyi");
    }

    public static void visitSite(Context context, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.setData(Uri.parse(url));
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    public static int dpToPx(Context context, int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics());
    }

    public static void shareText(Context context, @StringRes int shareTitle, String extraText) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, context.getString(shareTitle));
        intent.putExtra(Intent.EXTRA_TEXT, extraText);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(Intent.createChooser(intent, context.getString(shareTitle)));
    }

    public static void startActivity(Context context, Class<?> clazz) {
        if (context == null) {
            return;
        }
        Intent intent = new Intent(context, clazz);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
            if (context instanceof Activity) {
                ((Activity) context).overridePendingTransition(R.anim.aos_slide_in_right, R.anim.aos_slide_out_left);
            }
        } catch (Throwable ignored) {
        }
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private static boolean isVM64(Set<String> supportedABIs) {
        if (Build.SUPPORTED_64_BIT_ABIS.length == 0) {
            return false;
        }
        if (supportedABIs == null || supportedABIs.isEmpty()) {
            return true;
        }
        for (String supportedAbi : supportedABIs) {
            if ("arm64-v8a".endsWith(supportedAbi) || "x86_64".equals(supportedAbi) || "mips64".equals(supportedAbi)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> getABIsFromApk(String apk) {
        try (ZipFile apkFile = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = apkFile.entries();
            Set<String> supportedABIs = new HashSet<>();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.contains("../")) {
                    continue;
                }
                if (name.startsWith("lib/") && !entry.isDirectory() && name.endsWith(".so")) {
                    String supportedAbi = name.substring(name.indexOf("/") + 1, name.lastIndexOf("/"));
                    supportedABIs.add(supportedAbi);
                }
            }
            return supportedABIs;
        } catch (Exception ignored) {
        }
        return null;
    }

    public static boolean isApk64(String apk) {
        Set<String> abIsFromApk = getABIsFromApk(apk);
        return isVM64(abIsFromApk);
    }

    @SuppressWarnings("JavaReflectionMemberAccess")
    @SuppressLint("DiscouragedPrivateApi")
    public static boolean isAppSupport64bit(ApplicationInfo info) {
        try {
            Field primaryCpuAbiField = ApplicationInfo.class.getDeclaredField("primaryCpuAbi");
            String primaryCpuAbi = (String) primaryCpuAbiField.get(info);
            if (primaryCpuAbi == null) {
                return true;
            }
            return Arrays.asList("arm64-v8a", "x86_64").contains(primaryCpuAbi.toLowerCase());
        } catch (Throwable e) {
            return isApk64(info.sourceDir);
        }
    }

    public static List<ApplicationInfo> getInstalledApplications(PackageManager packageManager) {
        if (packageManager == null) {
            return Collections.emptyList();
        }
        @SuppressLint("WrongConstant")
        List<ApplicationInfo> installedApplications = packageManager.getInstalledApplications(
                PackageManager.GET_UNINSTALLED_PACKAGES | PackageManager.GET_DISABLED_COMPONENTS);
        int userApp = 0;
        for (ApplicationInfo installedApplication : installedApplications) {
            if ((installedApplication.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && userApp++ > 3) {
                return installedApplications;
            }
        }
        List<ApplicationInfo> applicationInfos = new ArrayList<>();
        for (int uid = 0; uid <= Process.LAST_APPLICATION_UID; uid++) {
            String[] packagesForUid = packageManager.getPackagesForUid(uid);
            if (packagesForUid == null) {
                continue;
            }
            for (String pkg : packagesForUid) {
                try {
                    applicationInfos.add(packageManager.getApplicationInfo(pkg, 0));
                } catch (PackageManager.NameNotFoundException ignored) {
                }
            }
        }
        return applicationInfos;
    }
}
