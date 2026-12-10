package app.prj007.player.ff;

import androidx.media3.common.util.UnstableApi;
import androidx.media3.decoder.DecoderException;

/** A failure in engine007's FFmpeg decoders. */
@UnstableApi
public final class FfDecoderException extends DecoderException {
    public FfDecoderException(String message) { super(message); }
    public FfDecoderException(String message, Throwable cause) { super(message, cause); }
}
