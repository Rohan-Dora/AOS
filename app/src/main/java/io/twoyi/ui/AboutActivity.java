/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi.ui;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Context;
import de.psdev.licensesdialog.LicensesDialog;
import de.psdev.licensesdialog.licenses.ApacheSoftwareLicense20;
import de.psdev.licensesdialog.licenses.BSD2ClauseLicense;
import de.psdev.licensesdialog.licenses.GnuGeneralPublicLicense20;
import de.psdev.licensesdialog.licenses.GnuLesserGeneralPublicLicense3;
import de.psdev.licensesdialog.licenses.License;
import de.psdev.licensesdialog.licenses.MITLicense;
import de.psdev.licensesdialog.model.Notice;
import de.psdev.licensesdialog.model.Notices;
import io.twoyi.R;
import io.twoyi.utils.RomManager;
import io.twoyi.utils.UIHelper;

/**
 * Modern About AOS screen with MPL-2.0 engine attribution and open-source notices.
 */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        View btnBack = findViewById(R.id.btnAboutBack);
        UIHelper.attachPressScale(btnBack);
        btnBack.setOnClickListener(v -> finishWithAnim());

        String versionName = "1.0.0";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            versionName = pi.versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        RomManager.RomInfo info = RomManager.getCurrentRomInfo(this);
        TextView ver = findViewById(R.id.aboutVersionText);
        ver.setText("v" + versionName + " · ROM " + (info.code > 0 ? info.code : "8.1"));

        bindRow(R.id.aboutRowRepo, R.drawable.ic_ph_star_bold, R.drawable.bg_icon_badge_cyan, R.color.aos_cyan,
                "AOS Repository", "github.com/RD7890/AOS", () -> UIHelper.goWebsite(this));

        bindRow(R.id.aboutRowUpstream, R.drawable.ic_ph_shield_check_bold, R.drawable.bg_icon_badge_indigo, R.color.aos_indigo,
                "Upstream Engine (Twoyi)", "MPL-2.0 container engine by weishu", () -> UIHelper.goUpstream(this));

        bindRow(R.id.aboutRowLicenses, R.drawable.ic_ph_info_bold, R.drawable.bg_icon_badge_emerald, R.color.aos_emerald,
                getString(R.string.notices_title), "View third-party & icon licenses", this::showLicenses);
    }

    @Override
    public void onBackPressed() {
        finishWithAnim();
    }

    private void finishWithAnim() {
        finish();
        overridePendingTransition(R.anim.aos_slide_in_left, R.anim.aos_slide_out_right);
    }

    private void bindRow(int id, @DrawableRes int iconRes, @DrawableRes int badgeBg,
                         @ColorRes int colorRes, String title, String summary, Runnable onClick) {
        View row = findViewById(id);
        ImageView icon = row.findViewById(R.id.settingIcon);
        TextView t = row.findViewById(R.id.settingTitle);
        TextView s = row.findViewById(R.id.settingSummary);
        icon.setImageResource(iconRes);
        icon.setBackgroundResource(badgeBg);
        icon.setImageTintList(ColorStateList.valueOf(getResources().getColor(colorRes)));
        t.setText(title);
        s.setText(summary);
        UIHelper.attachPressScale(row);
        row.setOnClickListener(v -> onClick.run());
    }

    private void showLicenses() {
        License mpl2 = new License() {
            @Override
            public String getName() {
                return "Mozilla Public License 2.0";
            }

            @Override
            public String readSummaryTextFromResources(Context context) {
                return "This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0. https://mozilla.org/MPL/2.0/";
            }

            @Override
            public String readFullTextFromResources(Context context) {
                return readSummaryTextFromResources(context);
            }

            @Override
            public String getVersion() {
                return "2.0";
            }

            @Override
            public String getUrl() {
                return "https://mozilla.org/MPL/2.0/";
            }
        };

        Notices notices = new Notices();
        notices.addNotice(new Notice("Twoyi", "https://github.com/twoyi/twoyi",
                "Copyright (c) weishu (tiann)", mpl2));
        notices.addNotice(new Notice("Phosphor Icons", "https://phosphoricons.com",
                "Copyright (c) Phosphor Icons", new MITLicense()));
        notices.addNotice(new Notice("AndroidP7Zip", "https://github.com/hzy3774/AndroidP7zip",
                "7-Zip Copyright (C) 1999-2020 Igor Pavlov.", new GnuLesserGeneralPublicLicense3()));
        notices.addNotice(new Notice("libsu", "https://github.com/topjohnwu/libsu",
                "topjohnwu", new ApacheSoftwareLicense20()));
        notices.addNotice(new Notice("qemu", "https://android.googlesource.com/platform/external/qemu",
                "qemu", new GnuGeneralPublicLicense20()));
        notices.addNotice(new Notice("LicenseDialog", "https://github.com/PSDev/LicensesDialog",
                "Copyright 2013 Philip Schiffer", new ApacheSoftwareLicense20()));
        notices.addNotice(new Notice("Glide", "https://github.com/bumptech/glide",
                "Copyright 2014 Google, Inc.", new BSD2ClauseLicense()));

        LicensesDialog dialog = new LicensesDialog.Builder(this)
                .setThemeResourceId(R.style.Theme_AOS_Dialog)
                .setNotices(notices)
                .build();
        try {
            dialog.show();
        } catch (Throwable ignored) {
        }
    }
}
