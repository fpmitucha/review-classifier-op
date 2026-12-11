#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sh scripts/build.sh
mkdir -p target/test-classes target/test-reports
find src/test/java -name '*.java' -print > target/test-sources.txt
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release 21 -encoding UTF-8 -Xlint:all -Werror \
  -cp 'target/classes:target/deps/*' -d target/test-classes @target/test-sources.txt
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp 'target/classes:target/test-classes:target/deps/*' \
  org.junit.platform.console.ConsoleLauncher execute --scan-class-path \
  --reports-dir target/test-reports --fail-if-no-tests --disable-ansi-colors
python3 scripts/test_report.py
