package com.hussein.mawaqit.data.remote

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import java.io.File

object DownloadService {

// refactor
    suspend fun downloadFile(
        url: String,
        outputFile: File,
        onProgress: suspend (Float) -> Unit
    ): Result<Unit> {
        val client = RemoteService.getClient()

        return try {
            val response = client.get(url)

            if (!response.status.isSuccess()) {
                return Result.failure(Exception("Download failed with HTTP status: ${response.status}"))
            }

            val contentLength = response.contentLength()
                ?: response.headers["Content-Length"]?.toLongOrNull()
                ?: -1L
            val channel = response.bodyAsChannel()

            outputFile.outputStream().use { output ->
                val buffer = ByteArray(1024 * 8)
                var bytesRead = 0L
                while (!channel.isClosedForRead) {
                    val read = channel.readAvailable(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    bytesRead += read

                    val progress = if (contentLength > 0) {
                        (bytesRead.toFloat() / contentLength).coerceIn(0f, 1f)
                    } else {
                        (1f - (1f / (1f + bytesRead / 500_000f))).coerceIn(0.05f, 0.95f)
                    }
                    onProgress(progress)
                }
            }
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


}
