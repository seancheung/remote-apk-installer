package com.remoteinstaller;

/**
 * 进程内单例，记录当前/最近一次安装任务的状态。
 * 网页通过 /status 接口轮询此处的快照。
 */
public class InstallStatusTracker {

    public enum State {
        IDLE,           // 空闲
        UPLOADING,      // 接收上传中
        EXTRACTING,     // 解压 XAPK 中
        INSTALLING,     // 已提交 PackageInstaller 会话
        PENDING_USER,   // 等待 TV 端用户确认安装对话框
        SUCCESS,        // 安装成功
        FAILED          // 安装失败
    }

    private static final InstallStatusTracker INSTANCE = new InstallStatusTracker();

    public static InstallStatusTracker get() {
        return INSTANCE;
    }

    private volatile State state = State.IDLE;
    private volatile String message = "空闲";
    private volatile String fileName = "";
    private volatile long updatedAt = System.currentTimeMillis();

    private InstallStatusTracker() {}

    public synchronized void set(State state, String message) {
        this.state = state;
        this.message = message;
        this.updatedAt = System.currentTimeMillis();
    }

    public synchronized void setFileName(String fileName) {
        this.fileName = fileName == null ? "" : fileName;
    }

    public synchronized String toJson() {
        return "{"
                + "\"state\":\"" + state.name() + "\","
                + "\"message\":\"" + escape(message) + "\","
                + "\"fileName\":\"" + escape(fileName) + "\","
                + "\"updatedAt\":" + updatedAt
                + "}";
    }

    private static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }
}
