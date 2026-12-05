#!/bin/bash
# 构建「HyperOS4 闹钟 Ext」LSPosed 模块
#
# 依赖：JDK 17、Android SDK build-tools(aapt2/d8/apksigner)、platform android.jar
# 用法：
#   JDK=/path/to/jdk BUILD_TOOLS=/path/to/build-tools ANDROID_JAR=/path/to/android.jar \
#   KS=/path/to/keystore.jks KS_PASS=xxxx KS_ALIAS=mr ./build.sh
#
# 不传 KS 时只产出未签名 APK（build/HyperOS4ClockExt-<ver>-unsigned.apk）。
set -euo pipefail

ROOT=$(cd "$(dirname "$0")" && pwd)
cd "$ROOT"

JDK=${JDK:?需要 JDK 17 路径}
BT=${BUILD_TOOLS:?需要 build-tools 路径}
AJ=${ANDROID_JAR:?需要 android.jar 路径}
KS=${KS:-}
KS_PASS=${KS_PASS:-}
KS_ALIAS=${KS_ALIAS:-mr}

# 版本号从 AndroidManifest 读取，保证 tag 与 APK 一致
VCODE=$(grep -o 'android:versionCode="[0-9]*"' module/AndroidManifest.xml | head -1 | grep -o '[0-9]*')
VNAME=$(grep -o 'android:versionName="[^"]*"' module/AndroidManifest.xml | head -1 | cut -d'"' -f2)
NAME="HyperOS4ClockExt-${VNAME}"

rm -rf build && mkdir -p build/classes build/stubcls build/dex build/res

echo "== 版本 ${VCODE}-${VNAME} =="

# 1. 编译 Xposed API 桩（仅编译期使用，不进 dex）
$JDK/bin/javac -source 8 -target 8 -nowarn -classpath "$AJ" -d build/stubcls $(find stubs -name "*.java")

# 2. 编译模块
$JDK/bin/javac -source 8 -target 8 -nowarn \
  -classpath "$AJ:build/stubcls" -d build/classes $(find module/src -name "*.java")

# 3. dex
$BT/d8 --lib "$AJ" --min-api 26 --output build/dex $(find build/classes -name "*.class")

# 4. 打包
$BT/aapt2 compile --dir module/res -o build/res/res.zip
$BT/aapt2 link -o build/base.apk -I "$AJ" --manifest module/AndroidManifest.xml build/res/res.zip \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$VCODE" --version-name "$VNAME"
cp build/base.apk build/unsigned.apk
python3 - "$ROOT" <<'PY'
import sys, zipfile, os
root = sys.argv[1]
z = zipfile.ZipFile(os.path.join(root, 'build/unsigned.apk'), 'a', zipfile.ZIP_DEFLATED)
z.write(os.path.join(root, 'build/dex/classes.dex'), 'classes.dex')
z.write(os.path.join(root, 'module/assets/xposed_init'), 'assets/xposed_init')
z.close()
PY

UNSIGNED="build/${NAME}-unsigned.apk"
mv build/unsigned.apk "$UNSIGNED"

# 5. 签名（可选）
if [ -n "$KS" ]; then
  [ -f "$KS" ] || { echo "找不到签名文件：$KS"; exit 1; }
  $BT/apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --ks-key-alias "$KS_ALIAS" --out "build/${NAME}.apk" "$UNSIGNED"
  $BT/apksigner verify --print-certs "build/${NAME}.apk" | head -5
  echo "done: build/${NAME}.apk"
else
  echo "done（未签名）: $UNSIGNED"
fi