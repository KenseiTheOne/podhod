#!/usr/bin/env bash
# Builds a signed release of Podhod from a clean tree and prepares its GitHub release.
#
#   scripts/release.sh X.Y.Z            tag vX.Y.Z, build, check, copy the APK; print the publish commands
#   scripts/release.sh X.Y.Z --publish  the same, then push main with the tag and create the GitHub release
#
# The APK lands in build/release/podhod-X.Y.Z-<versionCode>.apk: the name the app's updater looks for.
set -euo pipefail

usage() {
    echo "usage: scripts/release.sh X.Y.Z [--publish]" >&2
    exit 2
}

version=""
publish=false
for arg in "$@"; do
    case "$arg" in
        --publish) publish=true ;;
        -h|--help) usage ;;
        -*) echo "Unknown option: $arg" >&2; usage ;;
        *) [[ -z "$version" ]] || usage; version="$arg" ;;
    esac
done
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Version must look like 1.2.3, got '$version'." >&2; usage; }
tag="v$version"

root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"

die() {
    echo "release: $*" >&2
    exit 1
}

# --- Preconditions -----------------------------------------------------------------------------------------------

[[ -z "$(git status --porcelain)" ]] || die "the working tree is not clean (the version would get '-dirty'); commit or stash first."
branch="$(git rev-parse --abbrev-ref HEAD)"
[[ "$branch" == "main" ]] || die "releases are cut from main, not '$branch'."
git rev-parse -q --verify "refs/tags/$tag" >/dev/null && die "tag $tag already exists locally."
if remote_tag="$(git ls-remote --tags origin "refs/tags/$tag" 2>/dev/null)"; then
    [[ -z "$remote_tag" ]] || die "tag $tag already exists on origin."
else
    echo "release: warning: could not reach origin to check for $tag." >&2
fi

# Build environment (JAVA_HOME, ANDROID_HOME), as for any build of this project.
if [[ -f .envrc ]]; then
    # shellcheck disable=SC1091
    source .envrc
fi
[[ -n "${ANDROID_HOME:-}" ]] || die "ANDROID_HOME is not set (put it into .envrc)."
build_tools="$ANDROID_HOME/build-tools/36.0.0"
[[ -x "$build_tools/apksigner" && -x "$build_tools/aapt2" ]] || die "apksigner/aapt2 not found in $build_tools."

# --- Tag and build -----------------------------------------------------------------------------------------------

previous_tag="$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)"
git tag -a "$tag" -m "Podhod $version"
tag_created=true
# A failed build must not leave the tag behind, or the next attempt would refuse to run.
cleanup() {
    if [[ "${tag_created:-false}" == true ]]; then
        echo "release: removing tag $tag after the failure." >&2
        git tag -d "$tag" >/dev/null
    fi
}
trap cleanup EXIT

./gradlew assembleRelease

apk="app/build/outputs/apk/release/app-release.apk"
[[ -f "$apk" ]] || die "$apk is missing; an unsigned build (no keystore) produces app-release-unsigned.apk instead."

# --- Checks ------------------------------------------------------------------------------------------------------

"$build_tools/apksigner" verify "$apk" || die "$apk is not properly signed."
# Whole outputs first: with pipefail a reader that stops early (grep -m1, head) would kill the writer with SIGPIPE.
certs="$("$build_tools/apksigner" verify --print-certs "$apk")"
signer="$(grep 'certificate SHA-256 digest' <<<"$certs" | sed -n 1p)"

badging="$("$build_tools/aapt2" dump badging "$apk")"
badging="${badging%%$'\n'*}"
apk_name="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$badging")"
apk_code="$(sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" <<<"$badging")"
[[ "$apk_name" == "$version" ]] || die "the APK says versionName '$apk_name', expected '$version'."
[[ "$apk_code" =~ ^[0-9]+$ ]] || die "could not read versionCode from: $badging"

# --- Artifacts ---------------------------------------------------------------------------------------------------

out_dir="build/release"
mkdir -p "$out_dir"
out_apk="$out_dir/podhod-$version-$apk_code.apk"
cp "$apk" "$out_apk"

notes="$out_dir/notes-$version.md"
range="${previous_tag:+$previous_tag..}$tag"
{
    echo "## Что нового"
    echo
    git log --no-merges --pretty='- %s' "$range"
} >"$notes"

tag_created=false # the release is good: keep the tag
trap - EXIT

echo
echo "Release $version (versionCode $apk_code) is ready:"
echo "  APK:    $out_apk"
echo "  Signer: ${signer:-?}"
echo "  Notes:  $notes (edit before publishing; the app shows the first lines)"
echo

push_cmd=(git push origin main "$tag")
release_cmd=(gh release create "$tag" "$out_apk" --title "Подход $version" --notes-file "$notes")

if [[ "$publish" == true ]]; then
    "${push_cmd[@]}"
    "${release_cmd[@]}"
    echo "Published $tag."
else
    echo "To publish, run:"
    echo "  git push origin main $tag"
    echo "  gh release create $tag $out_apk --title \"Подход $version\" --notes-file $notes"
    echo
    echo "To drop this release instead: git tag -d $tag"
fi
