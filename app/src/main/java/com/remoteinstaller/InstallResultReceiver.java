package com.remoteinstaller;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.io.File;

/**
 * PackageInstaller Session 提交后的回调接收器。
 *
 * - STATUS_PENDING_USER_ACTION: 弹出系统安装确认对话框；同一 PendingIntent 会在用户操作后再次触发。
 * - STATUS_SUCCESS / 其它: 终态，清理临时解压目录。
 */
public class InstallResultReceiver extends BroadcastReceiver {

    private static final String TAG = "InstallResultReceiver";

    /** 解压临时目录路径，安装结束后由我们删除。 */
    public static final String EXTRA_EXTRACT_DIR = "extract_dir";
    /** 上传时的原始文件名，用于在 UI 反馈中带上语境。 */
    public static final String EXTRA_DISPLAY_NAME = "display_name";

    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Integer.MIN_VALUE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        String packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME);
        String extractDir = intent.getStringExtra(EXTRA_EXTRACT_DIR);
        String displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME);

        InstallStatusTracker tracker = InstallStatusTracker.get();

        switch (status) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION: {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        context.startActivity(confirm);
                        tracker.set(InstallStatusTracker.State.PENDING_USER,
                                "等待 TV 端确认安装" + (displayName != null ? "：" + displayName : ""));
                    } catch (Exception e) {
                        Log.e(TAG, "启动安装确认对话框失败", e);
                        tracker.set(InstallStatusTracker.State.FAILED,
                                "无法弹出安装确认对话框：" + e.getMessage());
                        toast(context, "无法弹出安装确认对话框");
                    }
                } else {
                    Log.w(TAG, "收到 PENDING_USER_ACTION 但没有 EXTRA_INTENT");
                }
                break;
            }
            case PackageInstaller.STATUS_SUCCESS:
                tracker.set(InstallStatusTracker.State.SUCCESS,
                        "安装成功" + (packageName != null ? "：" + packageName : ""));
                toast(context, "安装成功" + (packageName != null ? "：" + packageName : ""));
                cleanup(extractDir);
                break;
            default: {
                String reason = message != null ? message : "未知错误 (code=" + status + ")";
                tracker.set(InstallStatusTracker.State.FAILED, "安装失败：" + reason);
                toast(context, "安装失败：" + reason);
                Log.e(TAG, "安装失败 status=" + status + ", message=" + message);
                cleanup(extractDir);
                break;
            }
        }
    }

    private void cleanup(String path) {
        if (path == null) return;
        XapkInstaller.cleanup(new File(path));
    }

    /** Receiver 可能跑在系统进程主线程上下文里，Toast 调用本身也要在 Looper 线程，这里保险起见 post 到主线程。 */
    private void toast(Context context, String text) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_LONG).show());
    }
}
