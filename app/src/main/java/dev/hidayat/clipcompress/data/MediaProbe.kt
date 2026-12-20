package dev.hidayat.clipcompress.data

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import dev.hidayat.clipcompress.domain.MediaProbeParser
import dev.hidayat.clipcompress.model.InputFile
import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind

object MediaProbe {

    fun probe(context: Context, input: InputFile): MediaInfo {
        return try {
            val safUrl = input.localPath
                ?: FFmpegKitConfig.getSafParameterForRead(context, input.uri)
            if (safUrl.isBlank()) {
                return MediaInfo(kind = MediaKind.UNKNOWN, sizeBytes = input.sizeBytes)
            }
            val session = FFprobeKit.executeWithArguments(
                arrayOf(
                    "-v", "error",
                    "-print_format", "json",
                    "-show_format",
                    "-show_streams",
                    safUrl
                )
            )
            if (!ReturnCode.isSuccess(session.returnCode)) {
                return MediaInfo(kind = MediaKind.UNKNOWN, sizeBytes = input.sizeBytes)
            }
            MediaProbeParser.parse(session.output.orEmpty(), input.sizeBytes)
        } catch (_: Throwable) {
            MediaInfo(kind = MediaKind.UNKNOWN, sizeBytes = input.sizeBytes)
        }
    }
}
