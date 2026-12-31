if [ -f "$HOME/.next_termux" ]; then
    rm -f "$HOME/.next_termux"
    . "$HOME/termux.sh"
fi
ROOT="$HOME/rootfs"
if [ ! -d "$ROOT" ]; then
    rm -rf "$ROOT.tmp.$$"
    mkdir -p "$ROOT.tmp.$$" &&
        /system/bin/tar -xzf "$HOME/rootfs.bin" -C "$ROOT.tmp.$$" &&
        mv "$ROOT.tmp.$$" "$ROOT" &&
        printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\n' > "$ROOT/etc/resolv.conf" &&
        printf "PS1='\\\\w \\$ '\n" > "$ROOT/root/.profile" &&
        rm -f "$HOME/rootfs.bin"
fi
if [ -d "$ROOT" ]; then
    mkdir -p "$HOME/tmp" "$ROOT/usr/local/bin"
    cp "$HOME/pkg" "$ROOT/usr/local/bin/pkg" && chmod 755 "$ROOT/usr/local/bin/pkg"
    export PROOT_TMP_DIR="$HOME/tmp" PROOT_LOADER="$NATIVE/libloader.so" LD_LIBRARY_PATH="$HOME/lib"
    [ -f "$NATIVE/libloader32.so" ] && export PROOT_LOADER_32="$NATIVE/libloader32.so"
    for kind in toast clip vibrate notify; do
        printf '#!/bin/sh\nprintf "\\033]777;%s;%%s\\007" "$(printf %%s "$*" | tr -d "\\000-\\037;")" > /dev/tty\n' "$kind" > "$ROOT/usr/local/bin/terust-$kind"
        chmod 755 "$ROOT/usr/local/bin/terust-$kind"
    done
    STORAGE=""
    [ -r /storage/emulated/0 ] && STORAGE="-b /storage -b /storage/emulated/0:/sdcard"
    "$NATIVE/libproot.so" -0 --link2symlink --kill-on-exit -r "$ROOT" \
        -b /dev -b /proc -b /sys $STORAGE -w /root \
        /usr/bin/env -i HOME=/root TERM=xterm-256color LANG=C.UTF-8 \
        PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
        /bin/sh -l && exit
    unset LD_LIBRARY_PATH
fi
