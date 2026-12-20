#!/bin/sh

set -e
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.7
DIST_DIR="$APP_HOME/.gradle-dist/gradle-$GRADLE_VERSION"

if command -v gradle >/dev/null 2>&1; then
  exec gradle "$@"
fi

if [ ! -x "$DIST_DIR/bin/gradle" ]; then
  if ! command -v curl >/dev/null 2>&1 || ! command -v unzip >/dev/null 2>&1; then
    printf '%s\n' 'Gradle is not installed and curl/unzip are unavailable.' >&2
    exit 1
  fi
  mkdir -p "$APP_HOME/.gradle-dist"
  ARCHIVE="$APP_HOME/.gradle-dist/gradle-$GRADLE_VERSION-bin.zip"
  curl --fail --location --retry 2 --output "$ARCHIVE" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  unzip -q -o "$ARCHIVE" -d "$APP_HOME/.gradle-dist"
fi

exec "$DIST_DIR/bin/gradle" "$@"
