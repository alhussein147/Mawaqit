package com.hussein.mawaqit.infrastructure.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hussein.mawaqit.data.RecitationRepository
import com.hussein.mawaqit.data.remote.DownloadService
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

class SurahDownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val repo: RecitationRepository by inject()

    // TODO: LIMIT Parallel downloading to only 3 
    companion object {
        const val KEY_SURAH_NUMBER = "surah_number"
        const val KEY_RECITER_ID = "reciter_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_ERROR = "error"

        fun inputData(surahNumber: Int, reciterId: Long): Data = workDataOf(
            KEY_SURAH_NUMBER to surahNumber,
            KEY_RECITER_ID to reciterId
        )
    }

    override suspend fun doWork(): Result {
        val surahNumber = inputData.getInt(KEY_SURAH_NUMBER, -1)
        val reciterId = inputData.getLong(KEY_RECITER_ID, -1L)

        if (surahNumber == -1 || reciterId == -1L) {
            return Result.failure(workDataOf(KEY_ERROR to "Invalid surah number or reciter ID"))
        }

        val reciter = repo.getAudioSource(reciterId)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Reciter audio source not found"))

        val file = repo.surahFile(reciterId, surahNumber)

        // Already downloaded — nothing to do
        if (file.exists() && file.length() > 0) {
            return Result.success(workDataOf(KEY_FILE_PATH to file.absolutePath))
        }

        val parentDir = file.parentFile ?: return Result.failure(workDataOf(KEY_ERROR to "Invalid directory"))
        if (!parentDir.exists()) {
            parentDir.mkdirs()
        }
        val tempFile = File(parentDir, "${file.name}.tmp")

        return try {
            val url = repo.surahUrl(reciter, surahNumber)
                ?: return Result.failure(workDataOf(KEY_ERROR to "Surah audio URL not found"))
            Log.d("DownloadWorkManager", "doWork: $url")
            
            var lastProgress = -1f
            var lastUpdateTime = 0L
            try {
                setProgress(workDataOf(KEY_PROGRESS to 0f))
            } catch (e: Exception) {
                Log.w("DownloadWorkManager", "Failed to set initial progress", e)
            }

            val downloadResult = DownloadService.downloadFile(
                url = url,
                outputFile = tempFile,
                onProgress = { progress ->
                    val currentTime = System.currentTimeMillis()
                    if ((progress - lastProgress >= 0.01f && currentTime - lastUpdateTime >= 200L) || progress == 1f) {
                        lastProgress = progress
                        lastUpdateTime = currentTime
                        try {
                            setProgress(workDataOf(KEY_PROGRESS to progress))
                        } catch (e: Exception) {
                            Log.w("DownloadWorkManager", "Failed to update progress", e)
                        }
                    }
                }
            )

            if (downloadResult.isSuccess) {
                if (file.exists()) file.delete()
                val moved = if (tempFile.renameTo(file)) {
                    true
                } else {
                    try {
                        tempFile.copyTo(file, overwrite = true)
                        tempFile.delete()
                        true
                    } catch (e: Exception) {
                        Log.e("DownloadWorkManager", "Failed to copy temp file to target", e)
                        false
                    }
                }

                if (moved) {
                    Result.success(workDataOf(KEY_FILE_PATH to file.absolutePath))
                } else {
                    Result.failure(workDataOf(KEY_ERROR to "Failed to save downloaded file"))
                }
            } else {
                val exception = downloadResult.exceptionOrNull()
                Log.e("DownloadWorkManager", "Failed to download", exception)
                Result.failure(workDataOf(KEY_ERROR to (exception?.message ?: "Download failed")))
            }
        } catch (e: CancellationException) {
            Log.i("DownloadWorkManager", "Worker cancelled")
            throw e
        } catch (e: Exception) {
            Log.e("DownloadWorkManager", "Error in Worker", e)
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Unknown worker error")))
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }
}