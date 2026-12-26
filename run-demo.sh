#!/bin/sh
set -eu
cd "$(dirname "$0")/complaintSystem"
export SPRING_PROFILES_ACTIVE=demo
echo 'After startup, open http://127.0.0.1:8080 in your browser.'
exec ./mvnw spring-boot:run
