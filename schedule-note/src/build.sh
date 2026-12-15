#!/bin/bash
# 툭! 수동 빌드: aapt2 + javac + d8 + zipalign + apksigner (Gradle 없음)
#
# 필요한 것: JDK 17, Android SDK(build-tools 34+, platforms android-34)
# 환경변수로 위치를 지정할 수 있다:
#   JAVA_HOME       JDK 경로 (없으면 java 명령에서 추정)
#   ANDROID_SDK_ROOT 또는 ANDROID_HOME  SDK 경로
#   KEYSTORE        서명 키 경로 (없으면 ./debug.keystore를 새로 만든다.
#                   자기 키로 서명해야 업데이트가 이어지니, 만든 키는 보관할 것)
#   OUT             결과 APK 경로 (기본 ./tuk.apk)
#   VERSION_CODE / VERSION_NAME
set -e
SRC="$(cd "$(dirname "$0")" && pwd)"

if [ -z "${JAVA_HOME:-}" ]; then
  if [ -x "$HOME/workspace/tools/jdk17/bin/javac" ]; then
    JAVA_HOME="$HOME/workspace/tools/jdk17"
  elif command -v javac >/dev/null; then
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
  else
    echo "JDK 17이 필요합니다. JAVA_HOME을 지정하세요." >&2; exit 1
  fi
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$SDK" ]; then
  for cand in "$HOME/workspace/tools/android-sdk" "$HOME/Android/Sdk" \
              "$HOME/Library/Android/sdk" /opt/android-sdk /usr/lib/android-sdk; do
    [ -d "$cand/build-tools" ] && SDK="$cand" && break
  done
fi
[ -n "$SDK" ] && [ -d "$SDK/build-tools" ] || {
  echo "Android SDK를 찾지 못했습니다. ANDROID_SDK_ROOT를 지정하세요." >&2; exit 1; }
BT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)"
BT="${BT%/}"
AJAR="$SDK/platforms/android-34/android.jar"
[ -f "$AJAR" ] || AJAR="$(ls "$SDK"/platforms/*/android.jar | sort -V | tail -1)"
OUT="${OUT:-$SRC/tuk.apk}"
VERSION_CODE="${VERSION_CODE:-30}"
VERSION_NAME="${VERSION_NAME:-6.5}"
WORK="$SRC/build"
rm -rf "$WORK"; mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/dex"

"$BT/aapt2" compile --dir "$SRC/app/src/main/res" -o "$WORK/res.zip"
"$BT/aapt2" link -o "$WORK/unsigned.apk" -I "$AJAR" \
  --manifest "$SRC/app/src/main/AndroidManifest.xml" \
  --java "$WORK/gen" \
  --min-sdk-version 26 --target-sdk-version 35 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  "$WORK/res.zip"

find "$SRC/app/src/main/java" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" \
  -d "$WORK/classes" @"$WORK/sources.txt"

"$BT/d8" --lib "$AJAR" --min-api 26 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class')

cd "$WORK/dex" && "$JAVA_HOME/bin/jar" -uf "$WORK/unsigned.apk" classes.dex
"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"

KS="${KEYSTORE:-$SRC/debug.keystore}"
if [ ! -f "$KS" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KS" -storepass android \
    -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
  echo "새 서명 키를 만들었습니다: $KS (업데이트를 위해 보관하세요)"
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$WORK/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT" | head -5
ls -la "$OUT"
