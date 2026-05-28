# Remote Installer

Android TV应用，用于远程推送安装APK / XAPK文件。

## 功能特性

- 在Android TV上显示内网IP地址和端口号
- PC浏览器访问该地址，显示美观的上传界面
- 支持拖拽上传 `.apk` / `.xapk` / `.apks` / `.apkm`
- APK 走系统安装确认对话框；XAPK 自动解压并通过 `PackageInstaller` Session API 原子安装其中的 base + split APK
- 网页端轮询 `/status` 实时显示 TV 端的解压 / 安装 / 成功 / 失败状态
- 管理上传的安装包

> XAPK 支持范围：仅安装容器内的 split APK。容器内附带的 OBB 数据文件**不会**被写入 `/Android/obb/<包名>/`，如需 OBB 请通过其它方式放置到设备。

## 系统要求

- Android 10 (API Level 29)
- Android TV设备
- 已安装Android SDK Platform 29和Build Tools 29.0.3

## 构建说明

1. 确保已安装Android SDK Platform 29和Build Tools 29.0.3
2. 打开项目根目录

### Debug 构建
```bash
./gradlew assembleDebug
```
生成的APK位于：`app/build/outputs/apk/debug/app-debug.apk`

### Release 构建（已签名）

首次构建需要创建签名密钥：

1. 运行脚本创建 keystore：
   ```bash
   ./create-keystore.sh
   ```

2. 创建 `keystore.properties` 文件（脚本会自动创建，默认密码为 `android`）：
   ```properties
   storeFile=keystore/release.jks
   storePassword=your_store_password
   keyAlias=remote_installer
   keyPassword=your_key_password
   ```

3. 构建 release 版本：
   ```bash
   ./gradlew assembleRelease
   ```

4. 生成的已签名APK位于：`app/build/outputs/apk/release/app-release.apk`

**注意**：默认 keystore 密码为 `android`，仅用于测试。生产环境请使用强密码并妥善保管 keystore 文件。

## 使用方法

1. 将应用安装到Android TV设备
2. 打开应用，查看显示的IP地址和端口号（例如：http://192.168.1.100:8080）
3. 在PC浏览器中打开该地址
4. 上传APK或XAPK文件
5. TV端会自动安装（首次安装需要在 TV 端确认系统安装对话框）

## 技术栈

- Android SDK Platform 29
- NanoHTTPD (HTTP服务器)
- FileProvider (文件访问)
- Android TV Leanback支持

## 注意事项

- 确保TV和PC在同一局域网内
- 首次安装APK时，TV可能会弹出安装权限确认对话框
- 应用需要安装包安装权限才能正常工作

