#!/bin/bash
# 弱點掃描，任何一項有問題就失敗；release.sh check 會先跑這支，沒過就不能發佈。
#   套件漏洞（osv-scanner）  真正包進 APK 的套件，含間接相依，對照 OSV 漏洞資料庫（只送出套件名稱與版本）
#   外洩金鑰（gitleaks）     整個 git 歷史；結果會遮住金鑰內容
#   不安全寫法（mobsfscan）  Kotlin 與 AndroidManifest；確認過的誤判寫在 .mobsf，並註明理由
# 需要：brew install osv-scanner gitleaks uv
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
for tool in osv-scanner gitleaks uvx; do
  command -v "$tool" > /dev/null || { echo "缺少 $tool，先執行：brew install osv-scanner gitleaks uv"; exit 1; }
done

FAILED=()
echo "== 套件漏洞"
./gradlew --console=plain -q :app:writeReleaseLockfile
osv-scanner scan source --lockfile app/build/scan/gradle.lockfile || FAILED+=("套件漏洞")
echo "== 外洩金鑰"
gitleaks git --redact --no-banner .. || FAILED+=("外洩金鑰")
echo "== 不安全寫法"
uvx --from mobsfscan==1.2.0 mobsfscan --type android --exit-warning --config .mobsf app/src/main || FAILED+=("不安全寫法")

[ ${#FAILED[@]} = 0 ] || { echo "✗ 弱點掃描沒過：${FAILED[*]}"; exit 1; }
echo "✓ 弱點掃描通過"
