package com.remoteinstaller;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FileListActivity extends AppCompatActivity {
    private static final String TAG = "FileListActivity";
    private LinearLayout fileListContainer;
    private TextView tvNoFiles;
    private File uploadDir;
    private final ExecutorService installExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_file_list);

        fileListContainer = findViewById(R.id.fileListContainer);
        tvNoFiles = findViewById(R.id.tvNoFiles);

        uploadDir = new File(getFilesDir(), "apk_uploads");
        if (!uploadDir.exists()) {
            uploadDir.mkdirs();
        }

        loadFileList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从其他页面返回时刷新列表
        loadFileList();
    }

    private void loadFileList() {
        fileListContainer.removeAllViews();

        File[] files = uploadDir.listFiles((dir, name) -> {
            String lower = name.toLowerCase();
            return lower.endsWith(".apk") || XapkInstaller.isXapk(lower);
        });
        
        if (files == null || files.length == 0) {
            tvNoFiles.setVisibility(View.VISIBLE);
            return;
        }

        tvNoFiles.setVisibility(View.GONE);

        for (File file : files) {
            addFileItem(file);
        }
    }

    private void addFileItem(File file) {
        LinearLayout itemLayout = new LinearLayout(this);
        itemLayout.setOrientation(LinearLayout.HORIZONTAL);
        itemLayout.setPadding(32, 24, 32, 24);
        itemLayout.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // 文件信息
        LinearLayout infoLayout = new LinearLayout(this);
        infoLayout.setOrientation(LinearLayout.VERTICAL);
        infoLayout.setLayoutParams(new LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1.0f
        ));

        TextView tvFileName = new TextView(this);
        tvFileName.setText(file.getName());
        tvFileName.setTextSize(20);
        tvFileName.setTextColor(0xFFFFFFFF);
        tvFileName.setPadding(0, 0, 0, 8);

        TextView tvFileInfo = new TextView(this);
        long fileSize = file.length();
        String sizeText = formatFileSize(fileSize);
        String dateText = formatDate(file.lastModified());
        tvFileInfo.setText(sizeText + " • " + dateText);
        tvFileInfo.setTextSize(16);
        tvFileInfo.setTextColor(0xFFCCCCCC);

        infoLayout.addView(tvFileName);
        infoLayout.addView(tvFileInfo);

        // 安装按钮
        Button btnInstall = new Button(this);
        btnInstall.setText(R.string.install);
        btnInstall.setTextSize(18);
        btnInstall.setPadding(24, 16, 24, 16);
        btnInstall.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        btnInstall.setOnClickListener(v -> installApk(file));

        // 删除按钮
        Button btnDelete = new Button(this);
        btnDelete.setText(R.string.delete);
        btnDelete.setTextSize(18);
        btnDelete.setPadding(24, 16, 24, 16);
        btnDelete.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        btnDelete.setOnClickListener(v -> deleteApk(file));

        itemLayout.addView(infoLayout);
        itemLayout.addView(btnInstall);
        itemLayout.addView(btnDelete);

        fileListContainer.addView(itemLayout);

        // 添加分隔线
        View divider = new View(this);
        divider.setBackgroundColor(0xFF333333);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            2
        ));
        fileListContainer.addView(divider);
    }

    private void installApk(File apkFile) {
        if (XapkInstaller.isXapk(apkFile.getName())) {
            installXapk(apkFile);
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Uri apkUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                apkUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    apkFile
                );
            } else {
                apkUri = Uri.fromFile(apkFile);
            }

            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            startActivity(intent);
            Log.d(TAG, "安装APK: " + apkFile.getName());
        } catch (Exception e) {
            Log.e(TAG, "安装APK失败", e);
        }
    }

    /** 后台解压并通过 PackageInstaller 提交安装；UI 仅显示一次 Toast 提示。 */
    private void installXapk(File xapkFile) {
        Toast.makeText(this, "正在解压 " + xapkFile.getName() + "...", Toast.LENGTH_SHORT).show();
        installExecutor.submit(() -> {
            try {
                XapkInstaller.install(getApplicationContext(), xapkFile, xapkFile.getName());
            } catch (Exception e) {
                Log.e(TAG, "安装XAPK失败", e);
                InstallStatusTracker.get().set(InstallStatusTracker.State.FAILED,
                        "安装失败：" + e.getMessage());
                runOnUiThread(() -> Toast.makeText(FileListActivity.this,
                        "安装失败：" + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void deleteApk(File apkFile) {
        if (apkFile.delete()) {
            Log.d(TAG, "删除文件: " + apkFile.getName());
            loadFileList(); // 刷新列表
        } else {
            Log.e(TAG, "删除文件失败: " + apkFile.getName());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        installExecutor.shutdownNow();
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format(Locale.getDefault(), "%.2f KB", bytes / 1024.0);
        } else {
            return String.format(Locale.getDefault(), "%.2f MB", bytes / (1024.0 * 1024.0));
        }
    }

    private String formatDate(long timestamp) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }
}

