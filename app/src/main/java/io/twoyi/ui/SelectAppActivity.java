/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package io.twoyi.ui;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.CompoundButtonCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.twoyi.R;
import io.twoyi.utils.AppKV;
import io.twoyi.utils.CacheManager;
import io.twoyi.utils.IOUtils;
import io.twoyi.utils.Installer;
import io.twoyi.utils.LogEvents;
import io.twoyi.utils.UIHelper;
import io.twoyi.utils.image.GlideModule;

/**
 * Modern AOS App Importer with inline search, filter chips, and external APK picker.
 */
public class SelectAppActivity extends AppCompatActivity {

    private static final String TAG = "AOS-ImportApp";
    private static final int REQUEST_GET_FILE = 1;
    private static final int TAG_KEY = R.id.create_app_list;

    private ListAppAdapter mAdapter;
    private final List<AppItem> mDisplayItems = new ArrayList<>();
    private final List<AppItem> mAllApps = new ArrayList<>();
    private TextView mEmptyView;
    private TextView mChipHideSystem;
    private TextView mChipOnly64;
    private EditText mSearchInput;
    private View mClearSearch;

    private final Set<String> specifiedPackages = new HashSet<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_createapp);

        View btnBack = findViewById(R.id.btnBackApps);
        UIHelper.attachPressScale(btnBack);
        btnBack.setOnClickListener(v -> finishWithAnim());

        ListView listView = findViewById(R.id.create_app_list);
        mAdapter = new ListAppAdapter();
        listView.setAdapter(mAdapter);
        mEmptyView = findViewById(R.id.empty_view);
        listView.setEmptyView(mEmptyView);

        View btnPickApk = findViewById(R.id.btnPickExternalApk);
        UIHelper.attachPressScale(btnPickApk);
        btnPickApk.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.setType("application/vnd.android.package-archive");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(intent, REQUEST_GET_FILE);
            } catch (Throwable ignored) {
                Toast.makeText(getApplicationContext(), "Unable to open APK picker", Toast.LENGTH_SHORT).show();
            }
        });

        TextView createApp = findViewById(R.id.create_app_btn);
        UIHelper.attachPressScale(createApp);
        createApp.setOnClickListener(v -> {
            Set<AppItem> selectedApps = new HashSet<>();
            for (AppItem item : mDisplayItems) {
                if (item.selected) {
                    selectedApps.add(item);
                }
            }
            if (selectedApps.isEmpty()) {
                Toast.makeText(this, R.string.select_app_tips, Toast.LENGTH_SHORT).show();
                return;
            }
            selectComplete(selectedApps);
        });

        mSearchInput = findViewById(R.id.searchAppsInput);
        mClearSearch = findViewById(R.id.btnClearSearch);
        mClearSearch.setOnClickListener(v -> mSearchInput.setText(""));
        mSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mClearSearch.setVisibility(TextUtils.isEmpty(s) ? View.GONE : View.VISIBLE);
                filterListByText(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        mChipHideSystem = findViewById(R.id.chipHideSystem);
        mChipOnly64 = findViewById(R.id.chipOnly64);
        refreshChips();

        mChipHideSystem.setOnClickListener(v -> {
            boolean cur = AppKV.getBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_SYSTEM, true);
            AppKV.setBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_SYSTEM, !cur);
            refreshChips();
            loadAsync();
        });

        mChipOnly64.setOnClickListener(v -> {
            boolean cur = AppKV.getBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_32BIT, true);
            AppKV.setBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_32BIT, !cur);
            refreshChips();
            loadAsync();
        });

        Intent intent = getIntent();
        if (intent != null && intent.getData() != null && TextUtils.equals(intent.getData().getScheme(), "package")) {
            String part = intent.getData().getSchemeSpecificPart();
            if (part != null) {
                String[] split = part.split("\\|");
                specifiedPackages.clear();
                specifiedPackages.addAll(Arrays.asList(split));
                if (specifiedPackages.size() > 1) {
                    specifiedPackages.clear();
                }
            }
        }

        loadAsync();
    }

    @Override
    public void onBackPressed() {
        finishWithAnim();
    }

    private void finishWithAnim() {
        finish();
        overridePendingTransition(R.anim.aos_slide_in_left, R.anim.aos_slide_out_right);
    }

    private void refreshChips() {
        boolean hideSys = AppKV.getBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_SYSTEM, true);
        boolean only64 = AppKV.getBooleanConfig(this, AppKV.ADD_APP_NOT_SHOW_32BIT, true);
        styleChip(mChipHideSystem, hideSys);
        styleChip(mChipOnly64, only64);
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_unselected);
        chip.setTextColor(getResources().getColor(selected ? R.color.aos_cyan : R.color.aos_text_secondary));
    }

    private void selectComplete(Set<AppItem> pkgs) {
        if (pkgs.size() != 1) {
            Toast.makeText(getApplicationContext(), R.string.please_install_one_by_one, Toast.LENGTH_SHORT).show();
            return;
        }
        ProgressDialog progressDialog = UIHelper.getProgressDialog(this);
        progressDialog.setCancelable(false);
        progressDialog.show();

        for (AppItem pkg : pkgs) {
            List<File> apks = new ArrayList<>();
            ApplicationInfo ai = pkg.applicationInfo;
            apks.add(new File(ai.sourceDir));
            if (ai.splitSourceDirs != null) {
                for (String split : ai.splitSourceDirs) {
                    apks.add(new File(split));
                }
            }
            startInstall(apks, progressDialog, false);
        }
    }

    private void filterListByText(String query) {
        if (TextUtils.isEmpty(query)) {
            mDisplayItems.clear();
            mDisplayItems.addAll(mAllApps);
            notifyDataSetChangedWithSort();
            return;
        }
        String q = query.toLowerCase(Locale.US);
        List<AppItem> filtered = new ArrayList<>();
        for (AppItem item : mAllApps) {
            String name = item.name.toString().toLowerCase(Locale.US);
            String pkg = item.pkg.toString().toLowerCase(Locale.US);
            if (name.contains(q) || pkg.contains(q) || item.selected) {
                filtered.add(item);
            }
        }
        mDisplayItems.clear();
        mDisplayItems.addAll(filtered);
        notifyDataSetChangedWithSort();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (!(requestCode == REQUEST_GET_FILE && resultCode == Activity.RESULT_OK && data != null)) {
            return;
        }
        ClipData clipData = data.getClipData();
        List<Uri> fileUris = new ArrayList<>();
        if (clipData == null) {
            if (data.getData() != null) {
                fileUris.add(data.getData());
            }
        } else {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                fileUris.add(clipData.getItemAt(i).getUri());
            }
        }
        if (fileUris.isEmpty()) {
            Toast.makeText(getApplicationContext(), R.string.select_app_app_not_found, Toast.LENGTH_SHORT).show();
            return;
        }

        ProgressDialog dialog = UIHelper.getProgressDialog(this);
        dialog.setCancelable(false);
        dialog.show();

        UIHelper.defer().when(() -> {
            List<File> files = copyFilesFromUri(fileUris);
            if (!Installer.checkFile(getApplicationContext(), files)) {
                IOUtils.deleteAll(files);
                throw new RuntimeException("Invalid APK file");
            }
            return files;
        }).done(result -> startInstall(result, dialog, true))
                .fail(err -> runOnUiThread(() -> {
                    Toast.makeText(getApplicationContext(), getString(R.string.install_failed_reason, err.getMessage()), Toast.LENGTH_SHORT).show();
                    UIHelper.dismiss(dialog);
                }));
    }

    private List<File> copyFilesFromUri(List<Uri> fileUris) {
        List<File> files = new ArrayList<>();
        ContentResolver cr = getContentResolver();
        for (Uri uri : fileUris) {
            File tmp = new File(getCacheDir(), System.currentTimeMillis() + "_" + files.size() + ".apk");
            try (InputStream in = cr.openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                }
                files.add(tmp);
            } catch (IOException e) {
                LogEvents.trackError(e);
            }
        }
        return files;
    }

    private void startInstall(List<File> result, ProgressDialog dialog, boolean cleanFile) {
        Installer.installAsync(getApplicationContext(), result, new Installer.InstallResult() {
            @Override
            public void onSuccess(List<File> files) {
                if (cleanFile) {
                    IOUtils.deleteAll(files);
                }
                runOnUiThread(() -> {
                    Toast.makeText(getApplicationContext(), R.string.install_success, Toast.LENGTH_SHORT).show();
                    UIHelper.dismiss(dialog);
                    finishWithAnim();
                });
            }

            @Override
            public void onFail(List<File> files, String msg) {
                if (cleanFile) {
                    IOUtils.deleteAll(files);
                }
                runOnUiThread(() -> {
                    Toast.makeText(getApplicationContext(), getString(R.string.install_failed_reason, msg), Toast.LENGTH_LONG).show();
                    UIHelper.dismiss(dialog);
                });
            }
        });
    }

    private void loadAsync() {
        mEmptyView.setText(null);
        mDisplayItems.clear();
        mAdapter.notifyDataSetChanged();

        ProgressDialog progressDialog = UIHelper.getProgressDialog(this);
        progressDialog.setMessage("Scanning installed apps…");
        progressDialog.setCancelable(false);
        UIHelper.show(progressDialog);

        boolean specified = !specifiedPackages.isEmpty();
        AtomicBoolean specifiedFound = new AtomicBoolean(false);

        UIHelper.defer().when(() -> {
            PackageManager pm = getPackageManager();
            if (pm == null) {
                return Collections.<AppItem>emptyList();
            }
            List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
            List<AppItem> items = new ArrayList<>();
            int mask = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            PackageInfo sys = pm.getPackageInfo("android", PackageManager.GET_SIGNATURES);

            boolean noSystem = AppKV.getBooleanConfig(getApplicationContext(), AppKV.ADD_APP_NOT_SHOW_SYSTEM, true);
            boolean only64 = AppKV.getBooleanConfig(getApplicationContext(), AppKV.ADD_APP_NOT_SHOW_32BIT, true);

            for (ApplicationInfo app : apps) {
                if (TextUtils.equals(getPackageName(), app.packageName)) {
                    continue;
                }
                boolean isSys = (app.flags & mask) != 0 || isSystemApp(pm, app.packageName, sys);
                if (isSys && noSystem && !specified) {
                    continue;
                }
                if (only64 && !UIHelper.isAppSupport64bit(app)) {
                    continue;
                }
                AppItem item = new AppItem();
                item.applicationInfo = app;
                item.name = CacheManager.getLabel(getApplicationContext(), app, pm);
                item.pkg = app.packageName;
                if (specifiedPackages.contains(app.packageName)) {
                    item.selected = true;
                    specifiedFound.set(true);
                }
                items.add(item);
            }
            Collections.sort(items, (a, b) -> a.name.toString().compareToIgnoreCase(b.name.toString()));
            return items;
        }).done(v -> {
            mAllApps.clear();
            mAllApps.addAll(v);
            String q = mSearchInput.getText() == null ? "" : mSearchInput.getText().toString();
            filterListByText(q);

            if (v.isEmpty()) {
                mEmptyView.setText(R.string.create_app_all_apps_added);
            }
            if (specified && !specifiedFound.get()) {
                Toast.makeText(getApplicationContext(), R.string.select_app_app_not_found, Toast.LENGTH_SHORT).show();
            }
        }).always((d, p, e) -> UIHelper.dismiss(progressDialog));
    }

    private void notifyDataSetChangedWithSort() {
        Collections.sort(mDisplayItems, (o1, o2) -> {
            int w1 = o1.selected ? 1 : 0;
            int w2 = o2.selected ? 1 : 0;
            return w2 - w1;
        });
        mAdapter.notifyDataSetChanged();
    }

    private class ListAppAdapter extends BaseAdapter implements View.OnClickListener {
        @Override
        public int getCount() {
            return mDisplayItems.size();
        }

        @Override
        public AppItem getItem(int position) {
            return mDisplayItems.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder holder;
            if (convertView == null) {
                holder = new ViewHolder(SelectAppActivity.this, parent);
                convertView = holder.root;
                convertView.setTag(holder);
            } else {
                holder = (ViewHolder) convertView.getTag();
            }

            AppItem item = getItem(position);
            int[][] states = {{android.R.attr.state_checked}, {}};
            int[] colors = {getResources().getColor(R.color.aos_cyan), getResources().getColor(R.color.aos_text_muted)};
            CompoundButtonCompat.setButtonTintList(holder.checkBox, new ColorStateList(states, colors));

            GlideModule.loadApplicationIcon(getApplicationContext(), item.applicationInfo, holder.icon);
            holder.label.setText(item.name);
            String pkg = String.format(Locale.US, "%s · API %d%s", item.pkg,
                    item.applicationInfo.targetSdkVersion,
                    item.applicationInfo.splitPublicSourceDirs != null ? " · Split" : "");
            holder.pkg.setText(pkg);
            holder.checkBox.setChecked(item.selected);

            holder.root.setBackgroundResource(item.selected ? R.drawable.bg_hero_card : R.drawable.bg_row_card);
            holder.checkBox.setTag(TAG_KEY, position);
            holder.root.setTag(TAG_KEY, position);
            holder.root.setOnClickListener(this);
            holder.checkBox.setOnClickListener(this);
            return convertView;
        }

        @Override
        public void onClick(View v) {
            Object tag = v.getTag(TAG_KEY);
            if (!(tag instanceof Integer)) {
                return;
            }
            int position = (int) tag;
            AppItem picked = mDisplayItems.get(position);
            if (!UIHelper.isApk64(picked.applicationInfo.sourceDir)) {
                Toast.makeText(getApplicationContext(), R.string.unsupported_for_32bit_app, Toast.LENGTH_SHORT).show();
                return;
            }
            for (int i = 0; i < mDisplayItems.size(); i++) {
                mDisplayItems.get(i).selected = (position == i);
            }
            notifyDataSetChanged();
        }
    }

    static class ViewHolder {
        ImageView icon;
        TextView label;
        TextView pkg;
        CheckBox checkBox;
        View root;

        ViewHolder(Context context, ViewGroup parent) {
            root = LayoutInflater.from(context).inflate(R.layout.item_create_app, parent, false);
            icon = root.findViewById(R.id.item_app_icon);
            label = root.findViewById(R.id.item_app_name);
            pkg = root.findViewById(R.id.item_app_package);
            checkBox = root.findViewById(R.id.item_checkbox);
        }
    }

    private static class AppItem {
        private ApplicationInfo applicationInfo;
        private CharSequence name;
        private CharSequence pkg;
        private boolean selected;
    }

    public static boolean isSystemApp(PackageManager pm, String packageName, PackageInfo sys) {
        try {
            PackageInfo target = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            return target != null && target.signatures != null && sys.signatures[0].equals(target.signatures[0]);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
