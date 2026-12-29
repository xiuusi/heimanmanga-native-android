#!/usr/bin/env bash
set -euo pipefail

fail() {
  printf '错误：%s\n' "$*" >&2
  exit 1
}

cd "$(dirname "$0")/.."

KEY_PROPERTIES="${HEIMAN_KEY_PROPERTIES:-key.properties}"
if [[ "$KEY_PROPERTIES" != /* ]]; then
  KEY_PROPERTIES="$PWD/$KEY_PROPERTIES"
fi

load_key_properties() {
  local file="$1"
  local key value
  while IFS='=' read -r key value || [[ -n "${key}${value}" ]]; do
    key="${key//[[:space:]]/}"
    [[ -z "$key" || "$key" == \#* ]] && continue
    value="${value%$'\r'}"
    case "$key" in
      storeFile)
        if [[ -z "${HEIMAN_KEYSTORE_PATH:-}" ]]; then
          HEIMAN_KEYSTORE_PATH="$value"
        fi
        ;;
      storePassword)
        if [[ -z "${HEIMAN_STORE_PASSWORD:-}" ]]; then
          HEIMAN_STORE_PASSWORD="$value"
        fi
        ;;
      keyAlias)
        if [[ -z "${HEIMAN_KEY_ALIAS:-}" ]]; then
          HEIMAN_KEY_ALIAS="$value"
        fi
        ;;
      keyPassword)
        if [[ -z "${HEIMAN_KEY_PASSWORD:-}" ]]; then
          HEIMAN_KEY_PASSWORD="$value"
        fi
        ;;
    esac
  done < "$file"
}

missing=()
for variable in HEIMAN_KEYSTORE_PATH HEIMAN_STORE_PASSWORD HEIMAN_KEY_ALIAS HEIMAN_KEY_PASSWORD; do
  if [[ -z "${!variable:-}" ]]; then
    missing+=("$variable")
  fi
done

if (( ${#missing[@]} > 0 )); then
  if [[ -f "$KEY_PROPERTIES" ]]; then
    load_key_properties "$KEY_PROPERTIES"
  elif [[ -n "${HEIMAN_KEY_PROPERTIES:-}" ]]; then
    fail "key.properties 不存在：$KEY_PROPERTIES"
  fi
fi

missing=()
for variable in HEIMAN_KEYSTORE_PATH HEIMAN_STORE_PASSWORD HEIMAN_KEY_ALIAS HEIMAN_KEY_PASSWORD; do
  if [[ -z "${!variable:-}" ]]; then
    missing+=("$variable")
  fi
done
if (( ${#missing[@]} > 0 )); then
  fail "签名配置缺失：${missing[*]}；请提供 key.properties 或对应环境变量，不会回退 debug 签名"
fi

[[ -f "$HEIMAN_KEYSTORE_PATH" ]] || fail "签名 keystore 不存在：$HEIMAN_KEYSTORE_PATH"
HEIMAN_KEYSTORE_PATH="$(readlink -f "$HEIMAN_KEYSTORE_PATH")"
export HEIMAN_KEYSTORE_PATH HEIMAN_STORE_PASSWORD HEIMAN_KEY_ALIAS HEIMAN_KEY_PASSWORD

resolve_sdk_tool() {
  local name="$1"
  local override="$2"
  local root candidate latest=""

  if [[ -n "$override" ]]; then
    [[ -x "$override" ]] || fail "$name 不可执行：$override"
    printf '%s\n' "$override"
    return
  fi
  if command -v "$name" >/dev/null 2>&1; then
    command -v "$name"
    return
  fi
  for root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}"; do
    [[ -n "$root" && -d "$root/build-tools" ]] || continue
    for candidate in "$root"/build-tools/*/"$name"; do
      [[ -x "$candidate" ]] || continue
      if [[ -z "$latest" ]] || [[ "$(printf '%s\n' "$candidate" "$latest" | sort -V | tail -n 1)" == "$candidate" ]]; then
        latest="$candidate"
      fi
    done
  done
  [[ -n "$latest" ]] || fail "找不到 $name；请安装 Android build-tools 或设置 ${name^^}_BIN"
  printf '%s\n' "$latest"
}

APKSIGNER="$(resolve_sdk_tool apksigner "${APKSIGNER_BIN:-}")"
AAPT="$(resolve_sdk_tool aapt "${AAPT_BIN:-}")"

gradle_value() {
  local key="$1"
  awk -v key="$key" '
    $0 ~ "^[[:space:]]*" key "[[:space:]]*=" {
      value = $0
      sub("^[^=]*=[[:space:]]*", "", value)
      gsub(/"/, "", value)
      gsub(/[[:space:]]/, "", value)
      print value
      exit
    }
  ' app/build.gradle.kts
}

EXPECTED_PACKAGE="$(gradle_value applicationId)"
VERSION_CODE="$(gradle_value versionCode)"
VERSION_NAME="$(gradle_value versionName)"
[[ "$EXPECTED_PACKAGE" =~ ^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$ ]] || fail "无法解析 applicationId"
[[ "$VERSION_CODE" =~ ^[0-9]+$ ]] || fail "无法解析 versionCode"
[[ -n "$VERSION_NAME" ]] || fail "无法解析 versionName"

OUT_DIR="build/release"
ABIS=(arm64-v8a armeabi-v7a x86_64)
rm -rf -- "$OUT_DIR"
mkdir -p "$OUT_DIR"

printf '==> 构建 native-v%s 的三 ABI release APK\n' "$VERSION_NAME"
./gradlew assembleRelease

reference_digest=""
for abi in "${ABIS[@]}"; do
  source_apk="app/build/outputs/apk/release/app-${abi}-release.apk"
  [[ -f "$source_apk" ]] || fail "缺少 $abi 构建产物：$source_apk"
  output_apk="$OUT_DIR/heimanmanga-${VERSION_NAME}-${abi}-release.apk"
  cp -- "$source_apk" "$output_apk"

  badging="$("$AAPT" dump badging "$output_apk")" || fail "aapt 无法读取 $abi APK"
  package_line="${badging%%$'\n'*}"
  expected_prefix="package: name='${EXPECTED_PACKAGE}' versionCode='${VERSION_CODE}' versionName='${VERSION_NAME}'"
  [[ "$package_line" == "$expected_prefix"* ]] || fail "$abi APK 包名或版本不匹配：$package_line"

  certificate_output="$("$APKSIGNER" verify --verbose --print-certs "$output_apk")" || fail "$abi APK 签名验证失败"
  # 兼容旧版（Signer #1 certificate SHA-256 digest: ...）与新版 apksigner
  # （V2 Signer: certificate SHA-256 digest: ...）两种输出格式。
  digest="$(
    grep -m1 -E 'certificate SHA-256 digest:' <<< "$certificate_output" |
      sed -E 's/.*certificate SHA-256 digest:[[:space:]]*([0-9a-fA-F]+).*/\1/'
  )"
  [[ -n "$digest" ]] || fail "无法读取 $abi APK 的签名证书摘要"
  digest="${digest,,}"
  if [[ -z "$reference_digest" ]]; then
    reference_digest="$digest"
  elif [[ "$digest" != "$reference_digest" ]]; then
    fail "$abi APK 与其他 ABI 的签名证书不一致"
  fi
  printf '    已验证 %s\n' "$output_apk"
done

(
  cd "$OUT_DIR"
  sha256sum ./*.apk > SHA256SUMS
  sha256sum --check SHA256SUMS
)

printf '==> 发布产物位于 %s，建议标签 native-v%s\n' "$OUT_DIR" "$VERSION_NAME"
