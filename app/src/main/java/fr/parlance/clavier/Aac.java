package fr.parlance.clavier;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Encode une voix en AAC dans un fichier .m4a, lisible par WhatsApp, Signal, Teams, Gmail… */
final class Aac {
    private Aac() {}

    static void ecrire(float[] pcm, int rate, File sortie) throws IOException {
        if (pcm == null || pcm.length == 0) throw new IOException("vide");
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, rate >= 32000 ? 96000 : 48000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        MediaMuxer mux = null;
        boolean demarre = false;
        try {
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            mux = new MediaMuxer(sortie.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int piste = -1, lu = 0;
            long images = 0;
            boolean entreeFinie = false;
            long limite = System.currentTimeMillis() + 60000;
            while (System.currentTimeMillis() < limite) {
                if (!entreeFinie) {
                    int i = codec.dequeueInputBuffer(10000);
                    if (i >= 0) {
                        ByteBuffer b = codec.getInputBuffer(i);
                        b.clear();
                        b.order(ByteOrder.nativeOrder());
                        int n = Math.min(b.remaining() / 2, pcm.length - lu);
                        for (int k = 0; k < n; k++) {
                            float v = Math.max(-1f, Math.min(1f, pcm[lu + k]));
                            b.putShort((short) Math.round(v * 32767f));
                        }
                        long pts = images * 1_000_000L / rate;
                        images += n;
                        lu += n;
                        entreeFinie = lu >= pcm.length;
                        codec.queueInputBuffer(i, 0, n * 2, pts, entreeFinie ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    }
                }
                int o = codec.dequeueOutputBuffer(info, 10000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    piste = mux.addTrack(codec.getOutputFormat());
                    mux.start();
                    demarre = true;
                } else if (o >= 0) {
                    ByteBuffer b = codec.getOutputBuffer(o);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && piste >= 0 && b != null) {
                        b.position(info.offset);
                        b.limit(info.offset + info.size);
                        mux.writeSampleData(piste, b, info);
                    }
                    codec.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
                }
            }
            throw new IOException("encodage trop long");
        } finally {
            try { codec.stop(); } catch (IllegalStateException ignored) { }
            codec.release();
            if (mux != null) {
                try { if (demarre) mux.stop(); } catch (IllegalStateException ignored) { }
                mux.release();
            }
        }
    }
}
