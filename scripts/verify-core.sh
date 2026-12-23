#!/usr/bin/env bash
# Compiles and tests the framework-free core with javac (no Maven needed).
# JUNIT_JAR=junit-platform-console-standalone.jar; for dispatch tests also set
# DISPATCH_JDBC_URL (empty MySQL 8 schema) and JDBC_JAR.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JUNIT_JAR:?set JUNIT_JAR}"
out=$(mktemp -d)
sources=$(find common/src order-service/src payment-service/src dispatch-service/src -name '*.java' ! -name '*Application.java')
javac --release 21 -Xlint:all -Xlint:-processing -cp "$JUNIT_JAR" -d "$out" $sources
java ${DISPATCH_JDBC_URL:+-Ddispatch.jdbc.url="$DISPATCH_JDBC_URL"} \
  -Ddispatch.migration=dispatch-service/src/main/resources/db/migration/V1__dispatch.sql \
  -jar "$JUNIT_JAR" execute -cp "$out${JDBC_JAR:+:$JDBC_JAR}" --scan-classpath "$out" --details=summary --disable-banner
