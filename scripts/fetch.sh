#!/usr/bin/env bash
set -euo pipefail

TERMUX=https://packages.termux.dev/apt/termux-main
ALPINE=https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

get() { curl -fsSL --retry 3 -o "$2" "$1"; }

field() {
    awk -v p="$2" -v f="$3:" '/^Package:/{on=($2==p)} on && $1==f {print $2; exit}' "$1"
}

fetch_abi() {
    local abi=$1 deb=$2 alpine=$3
    local dir="$WORK/$abi" libs="app/src/main/jniLibs/$1" assets="app/src/main/assets/$1"
    mkdir -p "$dir/root" "$libs" "$assets"
    get "$TERMUX/dists/stable/main/binary-$deb/Packages" "$dir/Packages"
    for pkg in proot libtalloc libandroid-shmem; do
        get "$TERMUX/$(field "$dir/Packages" "$pkg" Filename)" "$dir/$pkg.deb"
        echo "$(field "$dir/Packages" "$pkg" SHA256)  $dir/$pkg.deb" | sha256sum -c -
        dpkg-deb -x "$dir/$pkg.deb" "$dir/root"
    done
    local usr="$dir/root/data/data/com.termux/files/usr"
    cp "$usr/bin/proot" "$libs/libproot.so"
    cp "$usr/libexec/proot/loader" "$libs/libloader.so"
    if [ -f "$usr/libexec/proot/loader32" ]; then
        cp "$usr/libexec/proot/loader32" "$libs/libloader32.so"
    fi
    cp -L "$usr/lib/libtalloc.so.2" "$assets/libtalloc.so.2"
    cp "$usr/lib/libandroid-shmem.so" "$assets/libandroid-shmem.so"

    get "$ALPINE/$alpine/latest-releases.yaml" "$dir/releases.yaml"
    local file
    file=$(grep -om1 "alpine-minirootfs-[0-9.]*-$alpine\.tar\.gz" "$dir/releases.yaml")
    get "$ALPINE/$alpine/$file" "$dir/$file"
    get "$ALPINE/$alpine/$file.sha256" "$dir/$file.sha256"
    (cd "$dir" && sha256sum -c "$file.sha256")
    cp "$dir/$file" "$assets/rootfs.bin"
    get "https://github.com/termux/termux-packages/releases/latest/download/bootstrap-$deb.zip" "$assets/termux.bin"
    unzip -tq "$assets/termux.bin"
}

fetch_abi armeabi-v7a arm armv7
fetch_abi arm64-v8a aarch64 aarch64
