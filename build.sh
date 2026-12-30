#!/bin/bash
# Ubuntu: apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
# Kullanım: KEYSTORE=anahtar.jks KSPASS=parola ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
ROOT=$PWD
W=${WORK:-/tmp/kalkan-build}
DL=${DL:-$W/dl}
mkdir -p "$DL"
get() { [ -s "$DL/$1" ] || curl -fsSL -o "$DL/$1" "$2"; }
get ocv.zip https://github.com/opencv/opencv/releases/download/4.10.0/opencv-4.10.0-android-sdk.zip
get yunet.onnx https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/face_detection_yunet/face_detection_yunet_2023mar.onnx
get sface.onnx https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/face_recognition_sface/face_recognition_sface_2021dec_int8.onnx
get android34.jar https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar
get hermes.tgz https://registry.npmjs.org/hermes-engine/-/hermes-engine-0.11.0.tgz
rm -rf "$W/o"; mkdir -p "$W/o"/{gen,cls,apk/lib/arm64-v8a,apk/assets,x}
unzip -q -o "$DL/ocv.zip" 'OpenCV-android-sdk/sdk/java/src/*' 'OpenCV-android-sdk/sdk/native/libs/arm64-v8a/*' 'OpenCV-android-sdk/sdk/etc/haarcascades/haarcascade_eye_tree_eyeglasses.xml' -d "$W/o/x"
tar -xzf "$DL/hermes.tgz" -C "$W/o/x" package/android/hermes-cppruntime-release.aar
unzip -q -o "$W/o/x/package/android/hermes-cppruntime-release.aar" jni/arm64-v8a/libc++_shared.so -d "$W/o/x"
SDK="$W/o/x/OpenCV-android-sdk/sdk"
cp "$SDK/native/libs/arm64-v8a/libopencv_java4.so" "$W/o/x/jni/arm64-v8a/libc++_shared.so" "$W/o/apk/lib/arm64-v8a/"
cp "$DL/yunet.onnx" "$DL/sface.onnx" "$W/o/apk/assets/"
cp "$SDK/etc/haarcascades/haarcascade_eye_tree_eyeglasses.xml" "$W/o/apk/assets/eye.xml"
aapt2 compile --dir res -o "$W/o/res.zip"
aapt2 link -I "$DL/android34.jar" --manifest AndroidManifest.xml --java "$W/o/gen" -A "$W/o/apk/assets" -0 onnx -o "$W/o/base.apk" "$W/o/res.zip"
# OpenCV'nin kamera görünümü sınıfları kullanılmıyor
find "$SDK/java/src" -name '*.java' ! -path '*/android/*' > "$W/o/src.txt"
printf '%s\n' "$SDK/java/src/org/opencv/android/Utils.java" >> "$W/o/src.txt"
find src "$W/o/gen" -name '*.java' >> "$W/o/src.txt"
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$DL/android34.jar" -d "$W/o/cls" @"$W/o/src.txt"
dalvik-exchange --dex --min-sdk-version=28 --output="$W/o/classes.dex" "$W/o/cls"
(cd "$W/o" && cp base.apk u.apk && zip -q -j u.apk classes.dex && cd apk && zip -q -r ../u.apk lib)
zipalign -f -p 4 "$W/o/u.apk" "$W/o/a.apk"
mkdir -p apk
apksigner sign --ks "$KEYSTORE" --ks-pass pass:"$KSPASS" --min-sdk-version 29 --v2-signing-enabled true --v4-signing-enabled false --out apk/GizlilikKalkani.apk "$W/o/a.apk"
apksigner verify apk/GizlilikKalkani.apk
ls -lh apk/GizlilikKalkani.apk
