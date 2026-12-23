#!/usr/bin/env bash
set -euo pipefail

# -----------------------------------------------------------------------------
# Move the Intelli Linux rootfs assets to a GitHub release.
#
# The app downloads two ~400 MB zips from the Intelli release:
#   https://github.com/spidertox/Intelli/releases/tag/rootfs-v2
# This script downloads them once, checks their SHA-256, and uploads them,
# byte for byte, to a release tag named "rootfs-v2" in the target repository.
# Set SRC_REPO to override the repository the files are downloaded from.
#
# Requirements:
#   - gh CLI, logged in (`gh auth login`)
#   - curl, sha256sum
#
# Usage:
#   scripts/migrate_rootfs.sh                 # download + verify + upload
#   scripts/migrate_rootfs.sh --skip-download # upload files already in ./rootfs-v2
#   scripts/migrate_rootfs.sh --update-code   # also rewrite the URLs in the app source
# -----------------------------------------------------------------------------

REPO="spidertox/Intelli"
TAG="rootfs-v2"
SRC_REPO="${SRC_REPO:-spidertox/Intelli}"
WORK_DIR="${ROOTFS_WORK_DIR:-$(pwd)/rootfs-v2}"

# name:sha256 (from app/src/main/java/ai/intelli/data/local/LocalEnvironmentManager.kt)
FILES=(
  "bootrapz_2026-11-19.zip:1fbf9c908375184a8c33c1ea6defbe9f74291488efee74f2760a08604a6f354b"
  "bootrapz_x86_64_2026-11-20.zip:efa5a6a098548444e7bc33e5e78bafa4389c27e923a4b9546c7ed5f119890e3b"
)

SKIP_DOWNLOAD=0
UPDATE_CODE=0
for arg in "$@"; do
  case "$arg" in
    --skip-download) SKIP_DOWNLOAD=1 ;;
    --update-code) UPDATE_CODE=1 ;;
  esac
done

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOCAL_ENV_FILE="$ROOT_DIR/app/src/main/java/ai/intelli/data/local/LocalEnvironmentManager.kt"

command -v gh >/dev/null || { echo "gh CLI is required"; exit 1; }
command -v sha256sum >/dev/null || { echo "sha256sum is required"; exit 1; }

gh auth status >/dev/null 2>&1 || { echo "Run: gh auth login"; exit 1; }

mkdir -p "$WORK_DIR"
cd "$WORK_DIR"

if [[ "$SKIP_DOWNLOAD" -eq 0 ]]; then
  for entry in "${FILES[@]}"; do
    name="${entry%%:*}"
    if [[ -f "$name" ]]; then
      echo "Already downloaded: $name"
      continue
    fi
    echo "Downloading $name from $SRC_REPO ..."
    curl -fL --retry 3 --retry-delay 2 \
      "https://github.com/$SRC_REPO/releases/download/$TAG/$name" \
      -o "$name"
  done
fi

echo "Verifying SHA-256 ..."
for entry in "${FILES[@]}"; do
  name="${entry%%:*}"
  want="${entry##*:}"
  got=$(sha256sum "$name" | awk '{print $1}')
  if [[ "$got" != "$want" ]]; then
    echo "SHA-256 mismatch for $name"
    echo "  expected: $want"
    echo "  got:      $got"
    exit 1
  fi
  echo "OK $name"
done

if ! gh release view "$TAG" --repo "$REPO" >/dev/null 2>&1; then
  echo "Creating release $TAG in $REPO ..."
  gh release create "$TAG" \
    --repo "$REPO" \
    --title "Intelli Linux rootfs $TAG" \
    --notes "Linux rootfs images used by the Intelli app (same files as the original rootfs-v2 release)." \
    --prerelease \
    --latest=false
fi

for entry in "${FILES[@]}"; do
  name="${entry%%:*}"
  echo "Uploading $name ..."
  gh release upload "$TAG" "$name" --repo "$REPO" --clobber
done

echo
echo "Done. Assets are live at:"
echo "  https://github.com/$REPO/releases/tag/$TAG"

if [[ "$UPDATE_CODE" -eq 1 ]]; then
  if [[ ! -f "$LOCAL_ENV_FILE" ]]; then
    echo "Could not find $LOCAL_ENV_FILE"
    exit 1
  fi
  echo "Updating $LOCAL_ENV_FILE ..."
  sed -i \
    -e "s#https://github.com/[^\"']*/releases/download/\\\$HARDCODED_ROOTFS_TAG#https://github.com/$REPO/releases/download/\$HARDCODED_ROOTFS_TAG#" \
    -e "s#https://github.com/[^\"']*/releases/tag/rootfs-v2#https://github.com/$REPO/releases/tag/$TAG#" \
    "$LOCAL_ENV_FILE"
  grep -n "HARDCODED_ROOTFS_URL\|GITHUB_ROOTFS_PAGE" "$LOCAL_ENV_FILE"
  echo "Code updated. Commit and push it, then bump version.json to ship a release."
else
  echo
  echo "Now update app/src/main/java/ai/intelli/data/local/LocalEnvironmentManager.kt:"
  echo "  HARDCODED_ROOTFS_URL -> https://github.com/$REPO/releases/download/$TAG/<asset>"
  echo "  GITHUB_ROOTFS_PAGE   -> https://github.com/$REPO/releases/tag/$TAG"
  echo "  (or re-run this script with --update-code)"
  echo "The SHA-256 values stay the same because the files are identical."
fi
echo
echo "Optional Hugging Face mirror (arm64 only):"
echo "  pip install -U huggingface_hub"
echo "  huggingface-cli login"
echo "  huggingface-cli upload spidertox/rootfs-v2 bootrapz_2026-11-19.zip"
echo "then update HUGGINGFACE_ROOTFS_URL / HUGGINGFACE_ROOTFS_PAGE in the same file."
