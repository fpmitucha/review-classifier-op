#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
if [ ! -f target/review-classifier.jar ]; then sh scripts/build.sh; fi
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp 'target/review-classifier.jar:target/deps/*' \
  ru.innopolis.reviews.infrastructure.Main "${1:-config/application.properties}"
