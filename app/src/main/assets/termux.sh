T="$HOME/termux"
P=/data/data/com.termux/files
if [ ! -d "$T/usr" ]; then
    echo "Preparando Termux..."
    TMP="$T/usr.tmp.$$"
    mkdir -p "$TMP" "$T/home" &&
        /system/bin/unzip -q "$HOME/termux.bin" -d "$TMP" &&
        while IFS= read -r line; do
            link="$TMP/${line#*←}"
            mkdir -p "${link%/*}" && ln -sf "${line%%←*}" "$link" || break
        done < "$TMP/SYMLINKS.txt" &&
        chmod -R 700 "$TMP" &&
        mkdir -p "$TMP/tmp" &&
        mv "$TMP" "$T/usr" &&
        rm -f "$HOME/termux.bin"
fi
if [ -d "$T/usr" ]; then
    mkdir -p "$HOME/tmp" "$T/home/storage"
    [ -e "$T/home/storage/shared" ] || ln -s /storage/emulated/0 "$T/home/storage/shared"
    export PROOT_TMP_DIR="$HOME/tmp" PROOT_LOADER="$NATIVE/libloader.so" LD_LIBRARY_PATH="$HOME/lib"
    [ -f "$NATIVE/libloader32.so" ] && export PROOT_LOADER_32="$NATIVE/libloader32.so"
    "$NATIVE/libproot.so" --link2symlink --kill-on-exit -b "$T:$P" -w "$P/home" \
        /system/bin/env -i HOME="$P/home" PREFIX="$P/usr" PATH="$P/usr/bin" TMPDIR="$P/usr/tmp" \
        TERM=xterm-256color LANG=en_US.UTF-8 ANDROID_ROOT=/system ANDROID_DATA=/data \
        LD_PRELOAD="$P/usr/lib/libtermux-exec-ld-preload.so" "$P/usr/bin/login" && exit
    unset LD_LIBRARY_PATH
fi
