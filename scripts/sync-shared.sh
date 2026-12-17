#!/usr/bin/env bash
# Kopieert de gedeelde gegevens (voedingslijst, rassen, weetjes) naar de Android- en de iOS-app.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
for file in foods breeds facts; do
  cp "$root/shared/$file.json" "$root/android/app/src/main/assets/$file.json"
  cp "$root/shared/$file.json" "$root/ios/MyDog/Resources/$file.json"
done
echo "foods.json, breeds.json en facts.json gesynchroniseerd."
