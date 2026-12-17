#!/usr/bin/env bash
# Build Wurst Adaptations, commit everything, push main + tag, and publish a
# GitHub Release with the built client jar attached as an asset.
#
# Usage:
#   ./scripts/publish.sh <version> [release-title] [--test]
#
# Examples:
#   ./scripts/publish.sh 0.1.0
#   ./scripts/publish.sh 0.2.0 "Density swap tuning" --test
#
# The GitHub token is taken from $GITHUB_TOKEN, or extracted from the origin
# remote URL if it embeds credentials (https://user:token@github.com/...).

set -euo pipefail

cd "$(dirname "$0")/.."

VERSION="${1:?usage: scripts/publish.sh <version> [title] [--test]}"
shift

TITLE="Wurst Adaptations v$VERSION"
RUN_TESTS=false
for arg in "$@"; do
	if [ "$arg" = "--test" ]; then
		RUN_TESTS=true
	else
		TITLE="$arg"
	fi
done

TAG="v$VERSION"
REPO="firebear732-lang/wurst-adaptations"
API="https://api.github.com/repos/$REPO"

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"

if $RUN_TESTS; then
	echo "==> Running gametest suite (needs a display or xvfb)..."
	./gradlew runClientGameTest --no-daemon
fi

echo "==> Building..."
./gradlew build -x test --no-daemon

JAR="$(ls build/libs/Wurst-Client-*-MC*.jar | grep -v sources | head -1)"
if [ -z "$JAR" ]; then
	echo "No client jar found in build/libs." >&2
	exit 1
fi
echo "==> Jar: $JAR"

echo "==> Committing..."
git add -A
if ! git diff --cached --quiet; then
	git commit -m "Release $TAG"
fi

echo "==> Pushing main and tag $TAG..."
git push origin main
if ! git tag "$TAG"; then
	echo "Tag $TAG already exists. Pick a new version." >&2
	exit 1
fi
git push origin "$TAG"

TOKEN="${GITHUB_TOKEN:-}"
if [ -z "$TOKEN" ]; then
	TOKEN="$(git remote get-url origin |
		sed -n 's#https://[^:]*:\([^@]*\)@.*#\1#p')"
fi
if [ -z "$TOKEN" ]; then
	echo "No GitHub token found (set GITHUB_TOKEN)." >&2
	exit 1
fi

AUTH=(-H "Authorization: token $TOKEN" -H "Accept: application/vnd.github+json")

echo "==> Creating release $TAG..."
RELEASE_JSON="$(curl -sf "${AUTH[@]}" -X POST "$API/releases" \
	-d "{\"tag_name\":\"$TAG\",\"name\":\"$TITLE\",\"body\":\"Built from commit $(git rev-parse --short HEAD). See ADAPTATIONS.md for the changelog.\",\"draft\":false}")"

UPLOAD_URL="$(echo "$RELEASE_JSON" | jq -r .upload_url)"
if [ -z "$UPLOAD_URL" ] || [ "$UPLOAD_URL" = "null" ]; then
	echo "Release creation failed." >&2
	exit 1
fi
# strip the {?name,label} template suffix from the upload URL
UPLOAD_URL="${UPLOAD_URL%\{*}"

echo "==> Uploading jar asset..."
for attempt in 1 2 3; do
	if curl -sf --max-time 300 "${AUTH[@]}" \
		-H "Content-Type: application/java-archive" \
		--data-binary "@$JAR" \
		"$UPLOAD_URL?name=$(basename "$JAR")" >/dev/null; then
		break
	fi
	echo "Upload attempt $attempt failed." >&2
	sleep 5
	if [ "$attempt" = 3 ]; then
		exit 1
	fi
done

echo "==> Done: $API/releases/tag/$TAG"
