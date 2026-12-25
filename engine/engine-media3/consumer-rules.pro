# FFmpeg audio extension adapted from Media3 (androidx.media3.decoder.ffmpeg).
# JNI_OnLoad looks both classes up by name and registers their native methods.
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.** {
    native <methods>;
}

# Called from native code.
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.FfmpegAudioDecoder {
  private java.nio.ByteBuffer growOutputBuffer(androidx.media3.decoder.SimpleDecoderOutputBuffer, int);
}
