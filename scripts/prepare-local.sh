#!/bin/sh
# Prepare local config files for building/running outside CI.
# Copies example templates to their real locations ONLY if missing;
# existing files (e.g. a real google-services.json from Firebase Console)
# are never overwritten. Safe to run repeatedly.
set -eu
cd "$(dirname "$0")/.."

copy_if_missing() {
  src="$1"
  dst="$2"
  if [ -f "$dst" ]; then
    echo "skip (already exists): $dst"
  elif [ -f "$src" ]; then
    cp "$src" "$dst"
    echo "created: $dst (from $src)"
  else
    echo "missing template: $src" >&2
  fi
}

copy_if_missing app/google-services.example.json app/google-services.json
copy_if_missing .env.example .env
copy_if_missing functions/.env.example functions/.env

cat <<'EOF'

Next steps:
1. For real Firebase backends, replace app/google-services.json (currently
   the dummy compile-only template) with the file from Firebase Console
   (Project settings > Your apps > Android app
   com.aistudio.simpalmustaqim.kmpzqt). Never commit the real file.
2. Fill real values in .env (Midtrans client key / backend URLs) as needed.
   The build falls back to .env.example when .env is absent.
3. Build with Android Studio / Firebase Studio, or run:
   ./gradlew :app:testDebugUnitTest
EOF
