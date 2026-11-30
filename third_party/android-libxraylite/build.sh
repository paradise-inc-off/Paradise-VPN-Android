#!/usr/bin/env bash
set -euo pipefail

source_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
project_dir=$(cd -- "$source_dir/../.." && pwd)
output=${1:-"$project_dir/app/libs/libv2ray-paradise.aar"}
output=$(realpath -m -- "$output")
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

export GOTOOLCHAIN=local
if [[ $(go env GOVERSION) != go1.27.4 ]]; then
    printf '%s\n' 'Use Go 1.27.4 to build this AndroidLibXrayLite revision.' >&2
    exit 1
fi

tag=v26.11.26
get_archive() {
    local name=$1
    local url=$2
    if [[ -n ${XRAY_DOWNLOAD_CACHE:-} && -f "$XRAY_DOWNLOAD_CACHE/$name" ]]; then
        cp -- "$XRAY_DOWNLOAD_CACHE/$name" "$work/$name"
    else
        curl --fail --silent --show-error --location --retry 3 "$url" --output "$work/$name"
    fi
}

get_archive source.tar.gz "https://codeload.github.com/2dust/AndroidLibXrayLite/tar.gz/refs/tags/$tag"
get_archive upstream.aar "https://github.com/2dust/AndroidLibXrayLite/releases/download/$tag/libv2ray.aar"
(
    cd -- "$work"
    sha256sum --check <<'CHECKSUMS'
aef1a10cbf0244a3735cfd785f579378ecbcf0d7e5afb800f16eb4bc5cbc1558  source.tar.gz
7d428665a2c56f6f9beefe3b18e785af1100cc0dc1da39fbfc0691bff7526859  upstream.aar
CHECKSUMS
    tar -xzf source.tar.gz
)
cd -- "$work/AndroidLibXrayLite-${tag#v}"
cp -- "$source_dir/go.mod" "$source_dir/go.sum" .
# Match the published AAR's geodata because upstream refreshes it during release.
unzip -oq "$work/upstream.aar" 'assets/*.dat'

export GOBIN="$work/bin"
export PATH="$GOBIN:$PATH"
binding_version=$(go list -m -f '{{.Version}}' golang.org/x/mobile)
go install "golang.org/x/mobile/cmd/gomobile@$binding_version" "golang.org/x/mobile/cmd/gobind@$binding_version"
gomobile bind -androidapi 24 -target android -trimpath \
    -ldflags='-s -w -buildid= -checklinkname=0' -o "$work/libv2ray-paradise.aar" .
install -D -m 0644 "$work/libv2ray-paradise.aar" "$output"
