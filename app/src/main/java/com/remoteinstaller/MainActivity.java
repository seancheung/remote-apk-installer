package com.remoteinstaller;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.util.Enumeration;

public class MainActivity extends AppCompatActivity {
    private TextView tvServerAddress;
    private TextView tvServerStatus;
    private TextView tvInstructionsTitle;
    private TextView tvInstructions;
    private TextView tvPermissionStatus;
    private Button btnGrantPermission;
    private Button btnInstallFiles;
    private InstallerServer server;
    private static final int START_PORT = 8080;
    private static final int END_PORT = 8099;
    private int actualPort = -1;
    private boolean hasInstallPermission = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvServerAddress = findViewById(R.id.tvServerAddress);
        tvServerStatus = findViewById(R.id.tvServerStatus);
        tvInstructionsTitle = findViewById(R.id.tvInstructionsTitle);
        tvInstructions = findViewById(R.id.tvInstructions);
        tvPermissionStatus = findViewById(R.id.tvPermissionStatus);
        btnGrantPermission = findViewById(R.id.btnGrantPermission);
        btnInstallFiles = findViewById(R.id.btnInstallFiles);

        // 检查安装权限
        checkInstallPermission();

        // 启动服务器
        startServer();

        // 设置按钮点击事件
        btnGrantPermission.setOnClickListener(v -> openInstallPermissionSettings());
        btnInstallFiles.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, FileListActivity.class);
            startActivity(intent);
        });
    }

    private void checkInstallPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Android 8.0及以上需要REQUEST_INSTALL_PACKAGES权限
            hasInstallPermission = getPackageManager().canRequestPackageInstalls();
        } else {
            // Android 8.0以下检查是否有安装权限
            hasInstallPermission = true; // 旧版本默认有权限
        }

        if (!hasInstallPermission) {
            // 没有权限：只显示权限提示和按钮
            tvInstructionsTitle.setVisibility(View.GONE);
            tvInstructions.setVisibility(View.GONE);
            btnInstallFiles.setVisibility(View.GONE);
            tvPermissionStatus.setVisibility(View.VISIBLE);
            btnGrantPermission.setVisibility(View.VISIBLE);
        } else {
            // 有权限：显示操作说明和安装包按钮
            tvInstructionsTitle.setVisibility(View.VISIBLE);
            tvInstructions.setVisibility(View.VISIBLE);
            btnInstallFiles.setVisibility(View.VISIBLE);
            tvPermissionStatus.setVisibility(View.GONE);
            btnGrantPermission.setVisibility(View.GONE);
        }
    }

    private void openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置返回时重新检查权限
        boolean oldPermission = hasInstallPermission;
        checkInstallPermission();
        // 如果权限状态改变，重新启动服务器
        if (oldPermission != hasInstallPermission) {
            if (server != null) {
                server.stop();
                server = null;
            }
            startServer();
        }
    }

    private void startServer() {
        // 如果没有安装权限，显示未授权状态
        if (!hasInstallPermission) {
            tvServerStatus.setText(R.string.server_unauthorized);
            tvServerStatus.setTextColor(Color.parseColor("#FFA500"));
            return;
        }

        String ipAddress = getLocalIpAddress();
        if (ipAddress == null) {
            tvServerAddress.setText("无法获取IP地址");
            tvServerStatus.setText("已停止");
            return;
        }

        // 自动分配可用端口
        int port = findAvailablePort();
        if (port == -1) {
            tvServerAddress.setText("无法找到可用端口");
            tvServerStatus.setText("已停止");
            return;
        }

        actualPort = port;
        String serverUrl = "http://" + ipAddress + ":" + port;
        tvServerAddress.setText(serverUrl);
        
        try {
            server = new InstallerServer(port, this);
            server.start();
            tvServerStatus.setText(R.string.server_running);
            tvServerStatus.setTextColor(Color.parseColor("#4CAF50"));
        } catch (Exception e) {
            e.printStackTrace();
            tvServerAddress.setText("启动服务器失败");
            tvServerStatus.setText("已停止");
        }
    }

    /**
     * 查找可用端口
     * @return 可用端口号，如果找不到返回-1
     */
    private int findAvailablePort() {
        for (int port = START_PORT; port <= END_PORT; port++) {
            if (isPortAvailable(port)) {
                return port;
            }
        }
        return -1;
    }

    /**
     * 检查端口是否可用
     * @param port 端口号
     * @return true表示可用，false表示不可用
     */
    private boolean isPortAvailable(int port) {
        ServerSocket serverSocket = null;
        try {
            serverSocket = new ServerSocket(port);
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            if (serverSocket != null) {
                try {
                    serverSocket.close();
                } catch (IOException e) {
                    // 忽略关闭异常
                }
            }
        }
    }

    private String getLocalIpAddress() {
        try {
            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
            while (networkInterfaces.hasMoreElements()) {
                NetworkInterface networkInterface = networkInterfaces.nextElement();
                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!address.isLoopbackAddress() && address.getHostAddress().indexOf(':') < 0) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (server != null) {
            server.stop();
        }
    }
}

