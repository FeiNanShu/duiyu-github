#!/bin/bash
set -e

export JAVA_HOME=/home/user/douyu-toolchain/jdk-17.0.21.1+2
BT=/home/user/douyu-toolchain/android-14
AJ=/home/user/douyu-toolchain/android-35/android.jar
P=/home/user/Doubao/chats/38452140298552322/duiyu-github
OUT=$P/build

mkdir -p $OUT/gen $OUT/classes $OUT/dex

echo "== 1. 编译资源 =="
$BT/aapt2 compile --dir $P/res -o $OUT/res.zip

echo "== 2. 链接资源 + 生成 R.java =="
$BT/aapt2 link -I $AJ \
  --manifest $P/AndroidManifest.xml \
  -o $OUT/unsigned.apk \
  --java $OUT/gen \
  $OUT/res.zip --auto-add-overlay

echo "== 3. 编译 Java =="
SRC=$(find $P/src $OUT/gen -name '*.java')
$JAVA_HOME/bin/javac -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath $AJ -d $OUT/classes $SRC 2>&1 | grep -v "bootstrap class path" || true

echo "== 4. dex =="
$BT/d8 --release --lib $AJ --min-api 21 \
  --output $OUT/dex $(find $OUT/classes -name '*.class')

echo "== 5. 打包 =="
cp $OUT/unsigned.apk $OUT/app-unsigned.apk
cd $OUT && cp dex/classes.dex ./classes.dex && zip -q -j app-unsigned.apk classes.dex

echo "== 6. 对齐 =="
$BT/zipalign -f 4 $OUT/app-unsigned.apk $OUT/app-aligned.apk

echo "== 7. 签名 =="
if [ ! -f $OUT/duiyu-debug.jks ]; then
  $JAVA_HOME/bin/keytool -genkeypair -keystore $OUT/duiyu-debug.jks \
    -alias duiyu -keyalg RSA -keysize 2048 -validity 12000 \
    -storepass android -keypass android \
    -dname "CN=Duiyu Github, O=FeiNanShu, C=CN"
fi
$BT/apksigner sign --ks $OUT/duiyu-debug.jks --ks-pass pass:android \
  --key-pass pass:android --out $OUT/duiyu-github-1.0.0.apk $OUT/app-aligned.apk

echo "== 完成 =="
ls -lh $OUT/duiyu-github-1.0.0.apk
