#!/bin/bash
# Uji unit JVM untuk logika murni rea-apk (tanpa perangkat Android):
# argumen tugas rea, matriks provider, parsing output, ResultStore.
set -e
export JAVA_HOME=/home/hatch/tools/jdk-21.0.13.1+2
export PATH=$JAVA_HOME/bin:$PATH
ROOT=/home/hatch/workspace/rea-apk
KOTLINC=/home/hatch/tools/kotlinc/bin/kotlinc
ANDROID_JAR=/home/hatch/tools/android-sdk/platforms/android-35/android.jar
SRC=$ROOT/app/src/main/java/com/hozinking/reaapk
OUT=/tmp/jvmtest-reaapk
rm -rf $OUT && mkdir -p $OUT

$KOTLINC -cp "$ANDROID_JAR" -d $OUT \
  $SRC/ReaTasks.kt $SRC/ProviderStatus.kt $SRC/OutputParser.kt $SRC/ResultStore.kt \
  $ROOT/test/TestMain.kt

java -cp "$OUT:/home/hatch/tools/kotlinc/lib/kotlin-stdlib.jar" com.hozinking.reaapk.TestMainKt
echo TESTS_OK
