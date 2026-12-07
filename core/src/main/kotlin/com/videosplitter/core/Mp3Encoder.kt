package com.videosplitter.core

import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.GetAudio
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Parse
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib

/**
 * Constant-bitrate MP3 encoder for 16-bit PCM.
 *
 * Android has no MP3 encoder in MediaCodec on most phones, and FFmpeg is off the table, so this
 * uses jump3r, a pure-Java port of LAME (LGPL-2.1+, Maven Central). Only jump3r's low-level
 * classes are used: its convenience `LameEncoder` depends on javax.sound, which Android lacks.
 */
class Mp3Encoder(
    inputSampleRate: Int,
    channels: Int,
    kbps: Int,
    outputSampleRate: Int = AudioMath.mp3OutputSampleRate(inputSampleRate, kbps),
) : AutoCloseable {

    val channels: Int = channels.coerceIn(1, 2)
    private val lame = Lame()
    private val gfp: LameGlobalFlags
    private var buffer = ByteArray(16 * 1024)
    private var closed = false

    init {
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val parse = Parse()
        val mpg = MPGLib()
        val intf = Interface()
        val common = Common()
        val gaud = GetAudio()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        gaud.setModules(parse, mpg)
        parse.setModules(ver, id3, p)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)

        gfp = lame.lame_init()
        gfp.num_channels = this.channels
        gfp.in_samplerate = inputSampleRate
        gfp.out_samplerate = outputSampleRate
        gfp.mode = if (this.channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        gfp.VBR = VbrMode.vbr_off
        gfp.brate = kbps
        gfp.quality = 5
        id3.id3tag_init(gfp)
        gfp.write_id3tag_automatic = false
        gfp.findReplayGain = false
        val rc = lame.lame_init_params(gfp)
        check(rc >= 0) { "MP3 encoder rejected the settings (code $rc)" }
    }

    /** Effective output sample rate chosen by the encoder. */
    val outputSampleRate: Int get() = gfp.out_samplerate

    /** Effective constant bitrate in kbps. */
    val bitrateKbps: Int get() = gfp.brate

    /**
     * Encodes interleaved 16-bit samples ([samples].size must be a multiple of [channels]).
     * Returns the MP3 bytes produced (possibly empty while the encoder buffers).
     */
    fun encode(samples: ShortArray, count: Int = samples.size): ByteArray {
        check(!closed)
        val frames = count / channels
        if (frames == 0) return ByteArray(0)
        val left = IntArray(frames)
        val right = IntArray(frames)
        for (i in 0 until frames) {
            left[i] = samples[i * channels].toInt() shl 16
            right[i] = if (channels == 2) samples[i * 2 + 1].toInt() shl 16 else left[i]
        }
        val needed = (1.25 * frames + 7200).toInt()
        if (buffer.size < needed) buffer = ByteArray(needed)
        val n = lame.lame_encode_buffer_int(gfp, left, right, frames, buffer, 0, buffer.size)
        check(n >= 0) { "MP3 encoding failed (code $n)" }
        return buffer.copyOf(n)
    }

    /** Flushes the remaining audio. Call once at the end. */
    fun flush(): ByteArray {
        check(!closed)
        val out = ByteArray(7200 + 16 * 1024)
        val n = lame.lame_encode_flush(gfp, out, 0, out.size)
        return if (n > 0) out.copyOf(n) else ByteArray(0)
    }

    override fun close() {
        if (!closed) {
            closed = true
            lame.lame_close(gfp)
        }
    }
}
