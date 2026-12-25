#!/usr/bin/env bash
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd -P)
ndk=$1
build=$2
out=$3
shift 3
bin=$(echo "$ndk"/toolchains/llvm/prebuilt/*/bin)
src=$root/third_party/ffmpeg
for abi in "$@"; do
    case $abi in
        arm64-v8a) arch=aarch64; target=aarch64-linux-android ;;
        armeabi-v7a) arch=arm; target=armv7a-linux-androideabi ;;
        x86_64) arch=x86_64; target=x86_64-linux-android ;;
        *) exit 1 ;;
    esac
    mkdir -p "$build/$abi" "$out/$abi"
    cd "$build/$abi"
    cc=$bin/${target}26-clang
    flags="-O2 -ffile-prefix-map=$root=."
    if [[ ! -f ffbuild/config.mak || "$src/configure" -nt ffbuild/config.mak || "$root/tools/native/build-ffmpeg.sh" -nt ffbuild/config.mak ]]; then
        "$src/configure" --target-os=android --arch="$arch" --enable-cross-compile \
            --cc="$cc" --ar="$bin/llvm-ar" --ranlib="$bin/llvm-ranlib" --nm="$bin/llvm-nm" \
            --strip="$bin/llvm-strip" --extra-cflags="$flags" --enable-pic --disable-debug \
            --disable-autodetect --disable-programs --disable-doc --disable-network \
            --disable-avformat --disable-avdevice --disable-avfilter --disable-swscale \
            --disable-everything --enable-decoder=hevc,ac3,eac3,dca,truehd,mp3,alac \
            --disable-x86asm --disable-symver
    fi
    make -j6 libavcodec/libavcodec.a libswresample/libswresample.a libavutil/libavutil.a
    native="$root/engine/engine-media3/src/main/cpp"
    glslc=$(echo "$ndk"/shader-tools/*/glslc)
    for stage in vert frag; do
        "$glslc" -O -mfmt=c "$native/yuv.$stage" -o "yuv.$stage.inc"
    done
    # No C++ runtime: the adapted Media3 JNI layer only uses the C API.
    "$cc++" -c -O2 -fPIC -fno-exceptions -fno-rtti "-ffile-prefix-map=$root=." -I. -I"$src" \
        "$native/ffmpeg_audio.cc" -o ffmpeg_audio.o
    "$cc" -shared -O2 "-ffile-prefix-map=$root=." -I. -I"$src" \
        "$native/hevc.c" ffmpeg_audio.o \
        libavcodec/libavcodec.a libswresample/libswresample.a libavutil/libavutil.a \
        -Wl,--exclude-libs,ALL,--gc-sections,-z,defs,-z,max-page-size=16384 \
        -landroid -lvulkan -llog -lEGL -lGLESv3 -lm -o "$out/$abi/libsakuro_ffmpeg.so"
done
