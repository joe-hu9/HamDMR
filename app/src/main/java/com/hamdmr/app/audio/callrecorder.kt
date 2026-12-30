package com.hamdmr.app.audio

import android.content.ContentValues
import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 通话录音。
 *
 * 录音文件保存到系统下载目录 Download/record：
 * - Android 10+：通过 MediaStore.Downloads 写入，无需存储权限；
 * - Android 6-9：直接写文件，需要 WRITE_EXTERNAL_STORAGE 运行时权限。
 * 编码统一 AAC / MPEG_4，采样率 44.1kHz。
 */
class CallRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var mediaUri: Uri? = null
    private var outFile: File? = null

    val isRecording: Boolean get() = recorder != null

    fun start(): Boolean {
        if (recorder != null) return false
        val fileName = "HamDMR_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())}.m4a"
        val r = if (Build.VERSION.SDK_INT >= 31) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/record")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri == null) {
                    r.release()
                    return false
                }
                mediaUri = uri
                val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                if (pfd == null) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    mediaUri = null
                    r.release()
                    return false
                }
                r.setOutputFile(pfd.fileDescriptor)
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "record")
                if (!dir.exists()) dir.mkdirs()
                val f = File(dir, fileName)
                outFile = f
                r.setOutputFile(f.absolutePath)
            }
            r.prepare()
            r.start()
            recorder = r
            true
        } catch (t: Throwable) {
            runCatching { r.release() }
            recorder = null
            // 失败时清理残留记录或空文件
            mediaUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            outFile?.takeIf { it.length() == 0L }?.delete()
            mediaUri = null
            outFile = null
            false
        }
    }

    fun stop() {
        val r = recorder ?: return
        runCatching { r.stop() }
        runCatching { r.release() }
        recorder = null
        mediaUri = null
        outFile = null
    }
}

/** 录音文件夹（Download/record）的信息查询与清理。 */
object RecordingStore {
    data class Info(val count: Int, val bytes: Long, val path: String)

    fun folder(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "record")

    fun folderPath(): String = folder().absolutePath

    fun info(context: Context): Info {
        return if (Build.VERSION.SDK_INT >= 29) {
            var count = 0
            var total = 0L
            runCatching {
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.MediaColumns.SIZE),
                    "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                    arrayOf(Environment.DIRECTORY_DOWNLOADS + "/record/"),
                    null
                )?.use { c ->
                    val sizeIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    while (c.moveToNext()) {
                        count++
                        total += c.getLong(sizeIdx)
                    }
                }
            }
            Info(count, total, folderPath())
        } else {
            val dir = folder()
            val files = dir.listFiles()?.filter { it.isFile } ?: emptyList()
            Info(files.size, files.sumOf { it.length() }, dir.absolutePath)
        }
    }

    /** 删除全部录音，返回删除的文件数 */
    fun deleteAll(context: Context): Int {
        return if (Build.VERSION.SDK_INT >= 29) {
            var deleted = 0
            runCatching {
                deleted = context.contentResolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                    arrayOf(Environment.DIRECTORY_DOWNLOADS + "/record/")
                )
            }.getOrDefault(0)
            deleted
        } else {
            val dir = folder()
            val files = dir.listFiles()?.filter { it.isFile } ?: emptyList()
            files.count { it.delete() }
        }
    }
}
