package com.remoteinstaller;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.util.Log;
import androidx.core.content.FileProvider;
import fi.iki.elonen.NanoHTTPD;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class InstallerServer extends NanoHTTPD {
    private static final String TAG = "InstallerServer";
    private Context context;
    private File uploadDir;

    public InstallerServer(int port, Context context) {
        super(port);
        this.context = context;
        this.uploadDir = new File(context.getFilesDir(), "apk_uploads");
        if (!uploadDir.exists()) {
            uploadDir.mkdirs();
        }
    }
    
    @Override
    public void start() throws IOException {
        // 设置超时时间为5分钟（300000毫秒），足够处理大文件上传
        super.start(300000, false);
    }

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        Method method = session.getMethod();

        if (Method.GET.equals(method) && "/".equals(uri)) {
            return newFixedLengthResponse(Response.Status.OK, "text/html", getUploadPage());
        }

        if (Method.POST.equals(method) && "/upload".equals(uri)) {
            return handleFileUpload(session);
        }

        return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not Found");
    }

    private String getUploadPage() {
        return "<!DOCTYPE html>\n" +
                "<html>\n" +
                "<head>\n" +
                "    <meta charset=\"UTF-8\">\n" +
                "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "    <title>远程安装 - 上传APK</title>\n" +
                "    <style>\n" +
                "        * { margin: 0; padding: 0; box-sizing: border-box; }\n" +
                "        body {\n" +
                "            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;\n" +
                "            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);\n" +
                "            min-height: 100vh;\n" +
                "            display: flex;\n" +
                "            justify-content: center;\n" +
                "            align-items: center;\n" +
                "            padding: 20px;\n" +
                "        }\n" +
                "        .container {\n" +
                "            background: white;\n" +
                "            border-radius: 20px;\n" +
                "            padding: 40px;\n" +
                "            max-width: 600px;\n" +
                "            width: 100%;\n" +
                "            box-shadow: 0 20px 60px rgba(0,0,0,0.3);\n" +
                "        }\n" +
                "        h1 {\n" +
                "            color: #333;\n" +
                "            margin-bottom: 10px;\n" +
                "            font-size: 32px;\n" +
                "        }\n" +
                "        .subtitle {\n" +
                "            color: #666;\n" +
                "            margin-bottom: 30px;\n" +
                "            font-size: 16px;\n" +
                "        }\n" +
                "        .upload-area {\n" +
                "            border: 3px dashed #667eea;\n" +
                "            border-radius: 15px;\n" +
                "            padding: 60px 20px;\n" +
                "            text-align: center;\n" +
                "            background: #f8f9ff;\n" +
                "            transition: all 0.3s;\n" +
                "            cursor: pointer;\n" +
                "            margin-bottom: 20px;\n" +
                "        }\n" +
                "        .upload-area:hover {\n" +
                "            border-color: #764ba2;\n" +
                "            background: #f0f2ff;\n" +
                "        }\n" +
                "        .upload-area.dragover {\n" +
                "            border-color: #764ba2;\n" +
                "            background: #e8ebff;\n" +
                "        }\n" +
                "        .upload-icon {\n" +
                "            font-size: 64px;\n" +
                "            margin-bottom: 20px;\n" +
                "        }\n" +
                "        .upload-text {\n" +
                "            color: #667eea;\n" +
                "            font-size: 18px;\n" +
                "            font-weight: 600;\n" +
                "            margin-bottom: 10px;\n" +
                "        }\n" +
                "        .upload-hint {\n" +
                "            color: #999;\n" +
                "            font-size: 14px;\n" +
                "        }\n" +
                "        input[type=\"file\"] {\n" +
                "            display: none;\n" +
                "        }\n" +
                "        .btn {\n" +
                "            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);\n" +
                "            color: white;\n" +
                "            border: none;\n" +
                "            padding: 15px 40px;\n" +
                "            border-radius: 25px;\n" +
                "            font-size: 16px;\n" +
                "            font-weight: 600;\n" +
                "            cursor: pointer;\n" +
                "            width: 100%;\n" +
                "            transition: transform 0.2s, box-shadow 0.2s;\n" +
                "            margin-top: 20px;\n" +
                "        }\n" +
                "        .btn:hover {\n" +
                "            transform: translateY(-2px);\n" +
                "            box-shadow: 0 10px 20px rgba(102, 126, 234, 0.4);\n" +
                "        }\n" +
                "        .btn:disabled {\n" +
                "            opacity: 0.6;\n" +
                "            cursor: not-allowed;\n" +
                "            transform: none;\n" +
                "        }\n" +
                "        .progress {\n" +
                "            display: none;\n" +
                "            margin-top: 20px;\n" +
                "        }\n" +
                "        .progress-bar {\n" +
                "            width: 100%;\n" +
                "            height: 8px;\n" +
                "            background: #e0e0e0;\n" +
                "            border-radius: 4px;\n" +
                "            overflow: hidden;\n" +
                "        }\n" +
                "        .progress-fill {\n" +
                "            height: 100%;\n" +
                "            background: linear-gradient(90deg, #667eea 0%, #764ba2 100%);\n" +
                "            width: 0%;\n" +
                "            transition: width 0.3s;\n" +
                "        }\n" +
                "        .message {\n" +
                "            margin-top: 20px;\n" +
                "            padding: 15px;\n" +
                "            border-radius: 10px;\n" +
                "            display: none;\n" +
                "        }\n" +
                "        .message.success {\n" +
                "            background: #d4edda;\n" +
                "            color: #155724;\n" +
                "            border: 1px solid #c3e6cb;\n" +
                "        }\n" +
                "        .message.error {\n" +
                "            background: #f8d7da;\n" +
                "            color: #721c24;\n" +
                "            border: 1px solid #f5c6cb;\n" +
                "        }\n" +
                "        .file-info {\n" +
                "            margin-top: 15px;\n" +
                "            padding: 15px;\n" +
                "            background: #f8f9fa;\n" +
                "            border-radius: 10px;\n" +
                "            display: none;\n" +
                "        }\n" +
                "        .file-name {\n" +
                "            font-weight: 600;\n" +
                "            color: #333;\n" +
                "            margin-bottom: 5px;\n" +
                "        }\n" +
                "        .file-size {\n" +
                "            color: #666;\n" +
                "            font-size: 14px;\n" +
                "        }\n" +
                "    </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "    <div class=\"container\">\n" +
                "        <h1>📱 远程安装</h1>\n" +
                "        <p class=\"subtitle\">上传APK文件到Android TV</p>\n" +
                "        \n" +
                "        <div class=\"upload-area\" id=\"uploadArea\">\n" +
                "            <div class=\"upload-icon\">📦</div>\n" +
                "            <div class=\"upload-text\">点击或拖拽APK文件到此处</div>\n" +
                "            <div class=\"upload-hint\">支持.apk格式文件</div>\n" +
                "        </div>\n" +
                "        \n" +
                "        <input type=\"file\" id=\"fileInput\" accept=\".apk\">\n" +
                "        \n" +
                "        <div class=\"file-info\" id=\"fileInfo\">\n" +
                "            <div class=\"file-name\" id=\"fileName\"></div>\n" +
                "            <div class=\"file-size\" id=\"fileSize\"></div>\n" +
                "        </div>\n" +
                "        \n" +
                "        <button class=\"btn\" id=\"uploadBtn\" disabled>上传并安装</button>\n" +
                "        \n" +
                "        <div class=\"progress\" id=\"progress\">\n" +
                "            <div class=\"progress-bar\">\n" +
                "                <div class=\"progress-fill\" id=\"progressFill\"></div>\n" +
                "            </div>\n" +
                "        </div>\n" +
                "        \n" +
                "        <div class=\"message\" id=\"message\"></div>\n" +
                "    </div>\n" +
                "    \n" +
                "    <script>\n" +
                "        const uploadArea = document.getElementById('uploadArea');\n" +
                "        const fileInput = document.getElementById('fileInput');\n" +
                "        const uploadBtn = document.getElementById('uploadBtn');\n" +
                "        const fileInfo = document.getElementById('fileInfo');\n" +
                "        const fileName = document.getElementById('fileName');\n" +
                "        const fileSize = document.getElementById('fileSize');\n" +
                "        const progress = document.getElementById('progress');\n" +
                "        const progressFill = document.getElementById('progressFill');\n" +
                "        const message = document.getElementById('message');\n" +
                "        \n" +
                "        let selectedFile = null;\n" +
                "        \n" +
                "        uploadArea.addEventListener('click', () => fileInput.click());\n" +
                "        \n" +
                "        uploadArea.addEventListener('dragover', (e) => {\n" +
                "            e.preventDefault();\n" +
                "            uploadArea.classList.add('dragover');\n" +
                "        });\n" +
                "        \n" +
                "        uploadArea.addEventListener('dragleave', () => {\n" +
                "            uploadArea.classList.remove('dragover');\n" +
                "        });\n" +
                "        \n" +
                "        uploadArea.addEventListener('drop', (e) => {\n" +
                "            e.preventDefault();\n" +
                "            uploadArea.classList.remove('dragover');\n" +
                "            const files = e.dataTransfer.files;\n" +
                "            if (files.length > 0) {\n" +
                "                handleFile(files[0]);\n" +
                "            }\n" +
                "        });\n" +
                "        \n" +
                "        fileInput.addEventListener('change', (e) => {\n" +
                "            if (e.target.files.length > 0) {\n" +
                "                handleFile(e.target.files[0]);\n" +
                "            }\n" +
                "        });\n" +
                "        \n" +
                "        function handleFile(file) {\n" +
                "            if (!file.name.toLowerCase().endsWith('.apk')) {\n" +
                "                showMessage('请选择APK文件', 'error');\n" +
                "                return;\n" +
                "            }\n" +
                "            \n" +
                "            selectedFile = file;\n" +
                "            fileName.textContent = file.name;\n" +
                "            fileSize.textContent = formatFileSize(file.size);\n" +
                "            fileInfo.style.display = 'block';\n" +
                "            uploadBtn.disabled = false;\n" +
                "            hideMessage();\n" +
                "        }\n" +
                "        \n" +
                "        function formatFileSize(bytes) {\n" +
                "            if (bytes === 0) return '0 Bytes';\n" +
                "            const k = 1024;\n" +
                "            const sizes = ['Bytes', 'KB', 'MB', 'GB'];\n" +
                "            const i = Math.floor(Math.log(bytes) / Math.log(k));\n" +
                "            return Math.round(bytes / Math.pow(k, i) * 100) / 100 + ' ' + sizes[i];\n" +
                "        }\n" +
                "        \n" +
                "        uploadBtn.addEventListener('click', () => {\n" +
                "            if (!selectedFile) return;\n" +
                "            \n" +
                "            uploadBtn.disabled = true;\n" +
                "            progress.style.display = 'block';\n" +
                "            progressFill.style.width = '0%';\n" +
                "            hideMessage();\n" +
                "            \n" +
                "            const formData = new FormData();\n" +
                "            formData.append('apk', selectedFile);\n" +
                "            \n" +
                "            const xhr = new XMLHttpRequest();\n" +
                "            \n" +
                "            // 设置超时时间为10分钟（600000毫秒），足够上传大文件\n" +
                "            xhr.timeout = 600000;\n" +
                "            \n" +
                "            xhr.upload.addEventListener('progress', (e) => {\n" +
                "                if (e.lengthComputable) {\n" +
                "                    const percentComplete = (e.loaded / e.total) * 100;\n" +
                "                    progressFill.style.width = percentComplete + '%';\n" +
                "                }\n" +
                "            });\n" +
                "            \n" +
                "            xhr.addEventListener('load', () => {\n" +
                "                if (xhr.status === 200) {\n" +
                "                    showMessage('上传成功！APK正在安装中...', 'success');\n" +
                "                    progressFill.style.width = '100%';\n" +
                "                    setTimeout(() => {\n" +
                "                        resetForm();\n" +
                "                    }, 3000);\n" +
                "                } else {\n" +
                "                    showMessage('上传失败：' + xhr.responseText, 'error');\n" +
                "                    uploadBtn.disabled = false;\n" +
                "                }\n" +
                "                progress.style.display = 'none';\n" +
                "            });\n" +
                "            \n" +
                "            xhr.addEventListener('error', () => {\n" +
                "                showMessage('上传失败：网络错误', 'error');\n" +
                "                uploadBtn.disabled = false;\n" +
                "                progress.style.display = 'none';\n" +
                "            });\n" +
                "            \n" +
                "            xhr.addEventListener('timeout', () => {\n" +
                "                showMessage('上传失败：请求超时，请检查网络连接或文件大小', 'error');\n" +
                "                uploadBtn.disabled = false;\n" +
                "                progress.style.display = 'none';\n" +
                "            });\n" +
                "            \n" +
                "            xhr.addEventListener('abort', () => {\n" +
                "                showMessage('上传已取消', 'error');\n" +
                "                uploadBtn.disabled = false;\n" +
                "                progress.style.display = 'none';\n" +
                "            });\n" +
                "            \n" +
                "            xhr.open('POST', '/upload');\n" +
                "            xhr.send(formData);\n" +
                "        });\n" +
                "        \n" +
                "        function showMessage(text, type) {\n" +
                "            message.textContent = text;\n" +
                "            message.className = 'message ' + type;\n" +
                "            message.style.display = 'block';\n" +
                "        }\n" +
                "        \n" +
                "        function hideMessage() {\n" +
                "            message.style.display = 'none';\n" +
                "        }\n" +
                "        \n" +
                "        function resetForm() {\n" +
                "            selectedFile = null;\n" +
                "            fileInput.value = '';\n" +
                "            fileInfo.style.display = 'none';\n" +
                "            uploadBtn.disabled = true;\n" +
                "            progressFill.style.width = '0%';\n" +
                "        }\n" +
                "    </script>\n" +
                "</body>\n" +
                "</html>";
    }

    private Response handleFileUpload(IHTTPSession session) {
        try {
            Map<String, String> files = new HashMap<>();
            Map<String, String> parms = new HashMap<>();
            
            // parseBody会解析multipart/form-data请求体，将文件保存到临时文件
            // files map中会包含字段名和临时文件路径的映射
            session.parseBody(files);
            
            Log.d(TAG, "解析上传请求，files keys: " + files.keySet());
            
            // NanoHTTPD会将上传的文件保存到临时文件，key是表单字段名
            String tempFile = files.get("apk");
            if (tempFile == null || tempFile.isEmpty()) {
                // 尝试其他可能的key（可能是其他字段名）
                for (String key : files.keySet()) {
                    String value = files.get(key);
                    if (value != null && !value.isEmpty() && 
                        (key.toLowerCase().contains("apk") || 
                         key.toLowerCase().contains("file") ||
                         value.toLowerCase().endsWith(".apk"))) {
                        tempFile = value;
                        Log.d(TAG, "找到文件，key: " + key + ", value: " + value);
                        break;
                    }
                }
            }
            
            if (tempFile == null || tempFile.isEmpty()) {
                Log.e(TAG, "未找到上传的文件，所有keys: " + files.keySet());
                return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "未找到上传的文件");
            }

            File tempApkFile = new File(tempFile);
            if (!tempApkFile.exists()) {
                Log.e(TAG, "临时文件不存在: " + tempFile);
                return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "临时文件不存在");
            }

            long fileSize = tempApkFile.length();
            Log.d(TAG, "接收到文件上传，临时文件: " + tempFile + ", 大小: " + fileSize + " bytes (" + (fileSize / 1024 / 1024) + " MB)");

            // 将文件移动到我们的目录
            String fileName = "app_" + System.currentTimeMillis() + ".apk";
            File apkFile = new File(uploadDir, fileName);
            
            // 复制文件
            copyFile(tempApkFile, apkFile);
            Log.d(TAG, "文件复制完成，目标文件: " + apkFile.getAbsolutePath() + ", 大小: " + apkFile.length());
            
            // 删除临时文件
            if (tempApkFile.delete()) {
                Log.d(TAG, "临时文件已删除");
            } else {
                Log.w(TAG, "临时文件删除失败: " + tempFile);
            }

            // 在后台线程中安装APK
            new InstallApkTask().execute(apkFile);

            return newFixedLengthResponse(Response.Status.OK, "text/plain", "文件上传成功，正在安装...");
        } catch (IOException e) {
            Log.e(TAG, "处理文件上传失败 - IOException", e);
            e.printStackTrace();
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "上传失败: " + e.getMessage());
        } catch (Exception e) {
            Log.e(TAG, "处理文件上传失败", e);
            e.printStackTrace();
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "上传失败: " + e.getMessage());
        }
    }

    private void copyFile(File source, File dest) throws IOException {
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = new java.io.FileInputStream(source);
            out = new FileOutputStream(dest);
            byte[] buffer = new byte[65536]; // 增加到64KB缓冲区，提高复制速度
            int length;
            long totalRead = 0;
            while ((length = in.read(buffer)) > 0) {
                out.write(buffer, 0, length);
                totalRead += length;
                // 每10MB输出一次日志
                if (totalRead % (10 * 1024 * 1024) == 0) {
                    Log.d(TAG, "文件复制进度: " + (totalRead / 1024 / 1024) + "MB");
                }
            }
            out.flush();
            Log.d(TAG, "文件复制完成，总大小: " + totalRead + " bytes");
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException e) {
                    Log.e(TAG, "关闭输入流失败", e);
                }
            }
            if (out != null) {
                try {
                    out.close();
                } catch (IOException e) {
                    Log.e(TAG, "关闭输出流失败", e);
                }
            }
        }
    }

    private class InstallApkTask extends AsyncTask<File, Void, Boolean> {
        @Override
        protected Boolean doInBackground(File... files) {
            File apkFile = files[0];
            try {
                // 安装APK
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                
                Uri apkUri;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    // Android 7.0及以上使用FileProvider
                    apkUri = FileProvider.getUriForFile(
                        context,
                        context.getPackageName() + ".fileprovider",
                        apkFile
                    );
                } else {
                    // Android 7.0以下直接使用file://
                    apkUri = Uri.fromFile(apkFile);
                }
                
                intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                context.startActivity(intent);

                // 不再自动删除APK文件，保留文件供用户手动管理
                Log.d(TAG, "APK安装请求已发送");

                return true;
            } catch (Exception e) {
                Log.e(TAG, "安装APK失败", e);
                return false;
            }
        }
    }
}

