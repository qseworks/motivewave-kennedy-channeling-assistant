#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

app=${MOTIVEWAVE_HOME:-/Applications/MotiveWave.app/Contents}
sdk=${MW_SDK:-"$app/Java/mwave_sdk.jar"}
runtime=${MW_RUNTIME:-"$app/Java/*:$app/javafx/*"}
if [[ -z "${JAVA_HOME:-}" && -x /opt/homebrew/opt/openjdk/bin/javac ]]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
[[ -f "$sdk" ]] || { echo "Set MW_SDK to your local mwave_sdk.jar" >&2; exit 1; }
[[ "${1:-}" == "" || "$1" == "--jar-only" ]] || { echo "Usage: ./build.sh [--jar-only]" >&2; exit 1; }

mkdir -p build dist
out=$(mktemp -d "$PWD/build/run.XXXXXXXX")
mkdir -p "$out/classes" "$out/tests" "$out/home"
name=KennedyChannelingAssistant.jar
javac --release 25 -encoding UTF-8 -Xlint:all -Werror -cp "$sdk" -d "$out/classes" src/com/qseworks/kennedy/*.java
jar --create --date=2026-01-01T00:00:00Z --no-manifest --file "$out/$name" -C "$out/classes" com

if [[ "${1:-}" != "--jar-only" ]]; then
  javac --release 25 -encoding UTF-8 -Xlint:all -Werror -cp "$out/$name:$sdk" -d "$out/tests" test/com/qseworks/kennedy/*.java
  # Load the packaged study, never the loose build classes. Application dependencies
  # resolve the SDK's runtime references. The desktop entry point is not started.
  java -Djava.awt.headless=true -Duser.home="$out/home" -Djava.util.prefs.userRoot="$out/home" \
    -cp "$out/tests:$out/$name:$sdk:$runtime" com.qseworks.kennedy.StudyTest "$out"
  cp "$out"/{bullish,bearish}.png build/
fi
cp "$out/$name" "dist/$name"
echo "Created dist/$name"
