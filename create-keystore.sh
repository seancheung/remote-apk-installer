#!/bin/bash

# 创建 keystore 目录
mkdir -p keystore

# 生成 keystore
keytool -genkey -v \
  -keystore keystore/release.jks \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias remote_installer \
  -storepass android \
  -keypass android \
  -dname "CN=Remote Installer, OU=Development, O=Remote Installer, L=Unknown, ST=Unknown, C=CN"

echo ""
echo "Keystore created successfully!"
echo ""
echo "Please create keystore.properties file with the following content:"
echo ""
echo "storeFile=keystore/release.jks"
echo "storePassword=android"
echo "keyAlias=remote_installer"
echo "keyPassword=android"
echo ""
echo "NOTE: Change the passwords for production use!"

