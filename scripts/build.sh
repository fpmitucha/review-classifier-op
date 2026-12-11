#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
python3 scripts/fetch_deps.py
mkdir -p target/classes
find src/main/java -name '*.java' -print > target/main-sources.txt
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release 21 -encoding UTF-8 -Xlint:all -Werror \
  -cp 'target/deps/*' -d target/classes @target/main-sources.txt
"${JAVA_HOME:+$JAVA_HOME/bin/}jar" --create --file target/review-classifier.jar \
  --main-class ru.innopolis.reviews.infrastructure.Main -C target/classes .
