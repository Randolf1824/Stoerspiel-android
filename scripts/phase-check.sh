#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Phase gate (AGENTS.md): runs ALL tests. Needs an emulator or the Pixel 7a.
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb"
command -v adb >/dev/null 2>&1 && ADB=adb

if ! "$ADB" devices | awk 'NR > 1 && $2 == "device"' | grep -q .; then
    echo "Kein Gerät (adb devices ist leer). Die Phase gilt als NICHT abgeschlossen." >&2
    exit 1
fi

./gradlew \
    :core:test \
    :ui:desktopTest \
    :app:testDebugUnitTest \
    :app:connectedDebugAndroidTest \
    lint \
    :app:assembleDebug \
    :desktop:assemble

echo "Phase Gate grün. Manuelle Checkliste in docs/manual-checks/ nicht vergessen."
