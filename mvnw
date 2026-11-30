#!/usr/bin/env sh
set -e

# Minimal Maven wrapper for *nix (no global Maven needed).
# Downloads Apache Maven once into .mvn/wrapper/dists and then runs it.

BASEDIR="$(cd "$(dirname "$0")" && pwd)"
MAVEN_VERSION="${MVNW_MAVEN_VERSION:-3.9.9}"

DIST_DIR="$BASEDIR/.mvn/wrapper/dists/apache-maven-$MAVEN_VERSION"
MAVEN_HOME="$DIST_DIR/apache-maven-$MAVEN_VERSION"
MAVEN_BIN="$MAVEN_HOME/bin/mvn"

if [ ! -f "$MAVEN_BIN" ]; then
  echo "Maven not found locally. Downloading Maven $MAVEN_VERSION..."
  mkdir -p "$DIST_DIR"
  ZIP="$DIST_DIR/apache-maven-$MAVEN_VERSION-bin.zip"
  URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$MAVEN_VERSION/apache-maven-$MAVEN_VERSION-bin.zip"
  if [ ! -f "$ZIP" ]; then
    if command -v curl >/dev/null 2>&1; then
      curl -fsSL "$URL" -o "$ZIP"
    elif command -v wget >/dev/null 2>&1; then
      wget -qO "$ZIP" "$URL"
    else
      echo "Neither curl nor wget is available to download Maven."
      exit 1
    fi
  fi
  (cd "$DIST_DIR" && unzip -oq "$ZIP")
fi

exec "$MAVEN_BIN" "$@"

