#!/bin/sh
# Maven Wrapper launcher. On first run this downloads the pinned Maven
# distribution named in .mvn/wrapper/maven-wrapper.properties (requires
# internet access to repo.maven.apache.org).
set -e
WRAPPER_DIR="$(cd "$(dirname "$0")" && pwd)"
WRAPPER_JAR="$WRAPPER_DIR/.mvn/wrapper/maven-wrapper.jar"
WRAPPER_PROPS="$WRAPPER_DIR/.mvn/wrapper/maven-wrapper.properties"

if [ ! -f "$WRAPPER_JAR" ]; then
  WRAPPER_URL=$(grep '^wrapperUrl=' "$WRAPPER_PROPS" | cut -d= -f2-)
  echo "Downloading Maven Wrapper from $WRAPPER_URL ..."
  curl -fsSL -o "$WRAPPER_JAR" "$WRAPPER_URL" || { echo "Could not download $WRAPPER_URL -- check your network settings."; exit 1; }
fi

if [ -n "$JAVA_HOME" ]; then
  JAVA_BIN="$JAVA_HOME/bin/java"
else
  JAVA_BIN="java"
fi

# -Dmaven.multiModuleProjectDirectory is required by Maven's launcher; the
# official mvnw script sets it to the project base directory.
exec "$JAVA_BIN" -Dmaven.multiModuleProjectDirectory="$WRAPPER_DIR" -cp "$WRAPPER_JAR" org.apache.maven.wrapper.MavenWrapperMain "$@"
