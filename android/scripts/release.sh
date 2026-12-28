#!/bin/bash
# 弱點掃描 → 測試 → build 並簽章 → 模擬器實測截圖 → 發佈「同一份」APK。
# 發佈方式：把 APK 推到只有一個 commit 的 apk 分支，GitHub Actions 再把它掛到 Releases（不 build、不需要金鑰）。
#   scripts/release.sh check     弱點掃描、測試、build、實測，截圖在 app/build/smoke/
#   scripts/release.sh publish   看過截圖後發佈；要先 commit 並 push，而且和 check 時是同一個 commit
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
APK=app/build/outputs/apk/release/app-release.apk
CHECKED=app/build/smoke/commit
BUILD=$(git rev-list --count HEAD)
SHA=$(git rev-parse HEAD)
VERSION="1.0.$BUILD"
[ -z "$(git status --porcelain)" ] || { echo "有還沒 commit 的變更"; exit 1; }

case "${1:-}" in
  check)
    rm -rf app/build/smoke "$APK"
    scripts/scan.sh
    ./gradlew --console=plain -q :app:testDebugUnitTest :app:lintRelease :app:assembleRelease -PGYMLOG_BUILD="$BUILD"
    scripts/emulator.sh start
    scripts/smoke.py "$APK" app/build/smoke
    echo "$SHA $(shasum -a 256 "$APK" | cut -d' ' -f1)" > "$CHECKED"
    echo "$VERSION 通過，截圖在 app/build/smoke/"
    ;;
  publish)
    [ "$(cat "$CHECKED" 2> /dev/null)" = "$SHA $(shasum -a 256 "$APK" | cut -d' ' -f1)" ] || { echo "這份 APK 還沒通過 check"; exit 1; }
    git fetch -q origin main
    git merge-base --is-ancestor "$SHA" origin/main || { echo "先 push main"; exit 1; }
    REMOTE=$(git remote get-url origin)
    TMP=$(mktemp -d)
    trap 'rm -rf "$TMP"' EXIT
    mkdir -p "$TMP/.github/workflows"
    cp "$APK" "$TMP/gym-log.apk"
    cp scripts/publish-workflow.yml "$TMP/.github/workflows/publish.yml"
    echo "$VERSION" > "$TMP/version"
    echo "$SHA" > "$TMP/commit"
    git -C "$TMP" init -q -b apk
    git -C "$TMP" add -A
    git -C "$TMP" commit -q -m "Android $VERSION"
    # apk 分支只放最新一份，覆蓋舊的，repo 才不會越來越大；歷史版本都在 Releases
    git -C "$TMP" push -q --force "$REMOTE" apk:apk
    echo "已送出 $VERSION"
    ;;
  *) echo "usage: $0 check|publish"; exit 2 ;;
esac
