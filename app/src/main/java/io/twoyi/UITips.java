/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi;

import android.app.Activity;
import android.os.Build;

import io.twoyi.utils.AppKV;
import io.twoyi.utils.UIHelper;

/**
 * Compatibility prompt for Android 12+ Phantom Process Killer.
 */
public class UITips {

    public static boolean checkForAndroid12(Activity activity, Runnable bootCallback) {
        boolean showTips = AppKV.getBooleanConfig(activity, AppKV.SHOW_ANDROID12_TIPS, true);
        boolean isAndroid12Plus = Build.VERSION.SDK_INT >= 31;

        if (!isAndroid12Plus || !showTips) {
            bootCallback.run();
            return true;
        }

        UIHelper.getDialogBuilder(activity)
                .setTitle(R.string.app_guide_title)
                .setMessage(R.string.tips_for_android12)
                .setCancelable(false)
                .setPositiveButton(R.string.donate_never_show, (dialog, which) -> {
                    dialog.dismiss();
                    AppKV.setBooleanConfig(activity, AppKV.SHOW_ANDROID12_TIPS, false);
                    bootCallback.run();
                })
                .setNegativeButton(R.string.look_it, (dialog, which) -> {
                    dialog.dismiss();
                    UIHelper.visitSite(activity, "https://github.com/twoyi/twoyi#readme");
                })
                .show();

        return false;
    }
}
