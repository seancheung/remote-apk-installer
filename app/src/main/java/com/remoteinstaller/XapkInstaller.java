package com.remoteinstaller;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 解压 XAPK / APKS / APKM 容器并通过 PackageInstaller Session API 原子安装
 * 其中包含的 base + split APK。
 *
 * 仅处理 split APK 部分；XAPK 中可能附带的 OBB 数据文件本版本不写入
 * /Android/obb/，需要的话用户须单独放置。
 */
public class XapkInstaller {

    private static final String TAG = "XapkInstaller";

    /** 仅按扩展名识别——避免为每次上传去读 ZIP 头。 */
    public static boolean isXapk(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        return lower.endsWith(".xapk") || lower.endsWith(".apks") || lower.endsWith(".apkm");
    }

    /**
     * 解压并提交安装。必须在工作线程调用——内含磁盘 IO 与流式拷贝。
     *
     * @param context      用于拿到 PackageInstaller 与发送 PendingIntent
     * @param xapkFile     XAPK / APKS / APKM 容器文件
     * @param displayName  反馈中用到的友好名称（一般是原始文件名）
     * @throws IOException 解压或写入 Session 失败
     */
    public static void install(Context context, File xapkFile, String displayName) throws IOException {
        InstallStatusTracker tracker = InstallStatusTracker.get();
        tracker.setFileName(displayName);
        tracker.set(InstallStatusTracker.State.EXTRACTING, "正在解压 " + displayName);

        File extractDir = new File(context.getCacheDir(),
                "xapk_extract_" + System.currentTimeMillis());
        if (!extractDir.mkdirs() && !extractDir.isDirectory()) {
            throw new IOException("无法创建解压目录: " + extractDir);
        }

        List<File> apkFiles;
        try {
            apkFiles = extractApks(xapkFile, extractDir);
        } catch (IOException e) {
            cleanup(extractDir);
            throw e;
        }

        if (apkFiles.isEmpty()) {
            cleanup(extractDir);
            throw new IOException("XAPK 中未找到任何 .apk 入口");
        }

        Log.d(TAG, "解压出 " + apkFiles.size() + " 个 APK，准备提交 PackageInstaller");
        tracker.set(InstallStatusTracker.State.INSTALLING,
                "正在安装 " + apkFiles.size() + " 个 APK 分包...");

        try {
            commitSession(context, apkFiles, extractDir, displayName);
        } catch (IOException e) {
            cleanup(extractDir);
            throw e;
        }
        // 注意：成功路径下 extractDir 在 InstallResultReceiver 收到 SUCCESS 后清理。
    }

    /** 把容器中所有 .apk 入口扁平化拷贝到 extractDir，返回拷出来的文件列表。 */
    private static List<File> extractApks(File xapkFile, File extractDir) throws IOException {
        List<File> result = new ArrayList<>();
        try (ZipFile zip = new ZipFile(xapkFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (!name.toLowerCase().endsWith(".apk")) continue;

                // 取末段做文件名，避免 zip 内子目录被复制出来；遇到重名时加序号兜底。
                String simpleName = name.substring(name.lastIndexOf('/') + 1);
                File outFile = uniqueFile(extractDir, simpleName);
                try (InputStream in = zip.getInputStream(entry);
                     OutputStream out = new FileOutputStream(outFile)) {
                    copyStream(in, out);
                }
                result.add(outFile);
                Log.d(TAG, "已解压: " + outFile.getName() + " (" + outFile.length() + " bytes)");
            }
        }
        return result;
    }

    /** 解压目录里万一已存在同名条目，加 _1/_2 后缀避免覆盖。 */
    private static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            File candidate = new File(dir, stem + "_" + i + ext);
            if (!candidate.exists()) return candidate;
        }
        // 极端兜底
        return new File(dir, stem + "_" + System.nanoTime() + ext);
    }

    private static void commitSession(Context context, List<File> apkFiles,
                                      File extractDir, String displayName) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);

        long totalSize = 0;
        for (File f : apkFiles) totalSize += f.length();
        params.setSize(totalSize);

        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        try {
            for (File apk : apkFiles) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite(apk.getName(), 0, apk.length())) {
                    copyStream(in, out);
                    session.fsync(out);
                }
            }

            Intent intent = new Intent(context, InstallResultReceiver.class);
            intent.putExtra(InstallResultReceiver.EXTRA_EXTRACT_DIR, extractDir.getAbsolutePath());
            intent.putExtra(InstallResultReceiver.EXTRA_DISPLAY_NAME, displayName);
            // Android 12+ 要求显式 FLAG_MUTABLE，否则系统无法在回调时塞入 EXTRA_STATUS 等扩展。
            // compileSdk 29 还没有 VERSION_CODES.S / FLAG_MUTABLE 常量，这里用数值（31 / 0x02000000）兼容运行时。
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= 0x02000000;
            }
            PendingIntent pi = PendingIntent.getBroadcast(context, sessionId, intent, flags);
            session.commit(pi.getIntentSender());
        } finally {
            session.close();
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        out.flush();
    }

    /** 递归删除目录及其内容；失败仅记日志。 */
    static void cleanup(File dir) {
        if (dir == null || !dir.exists()) return;
        if (dir.isDirectory()) {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File f : children) cleanup(f);
            }
        }
        if (!dir.delete()) {
            Log.w(TAG, "清理失败: " + dir.getAbsolutePath());
        }
    }
}
