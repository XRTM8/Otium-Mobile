package com.otium.desktop.pdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Zero-bloat OCR helper using built-in Windows 10/11 `Windows.Media.Ocr` APIs
 * via PowerShell WinRT. Supports any installed Windows OCR language pack (e.g. `ar`, `en`).
 */
object WindowsOcrHelper {

    fun isSupported(): Boolean = System.getProperty("os.name").lowercase().contains("win")

    suspend fun recognizeImageFile(
        imageFile: File,
        languageTag: String = "ar"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isSupported()) error("Windows OCR is only available on Windows 10/11")
            if (!imageFile.exists()) error("Image file does not exist")
            val safePath = imageFile.absolutePath.replace("'", "''")
            val safeLang = languageTag.replace(Regex("[^a-zA-Z-]"), "").ifBlank { "en" }
            val script = """
                Add-Type -AssemblyName System.Runtime.WindowsRuntime
                [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime] | Out-Null
                [Windows.Graphics.Imaging.BitmapDecoder,Windows.Foundation,ContentType=WindowsRuntime] | Out-Null
                [Windows.Storage.StorageFile,Windows.Foundation,ContentType=WindowsRuntime] | Out-Null
                function Await-Op(${'$'}op, ${'$'}type) {
                    ${'$'}m = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0].MakeGenericMethod(${'$'}type)
                    ${'$'}t = ${'$'}m.Invoke(${'$'}null, @(${'$'}op))
                    ${'$'}t.Wait()
                    return ${'$'}t.Result
                }
                ${'$'}lang = New-Object Windows.Globalization.Language('$safeLang')
                ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage(${'$'}lang)
                if (${'$'}null -eq ${'$'}engine) { ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages() }
                if (${'$'}null -eq ${'$'}engine) { throw 'No Windows OCR language pack available' }
                ${'$'}file = Await-Op ([Windows.Storage.StorageFile]::GetFileFromPathAsync('$safePath')) ([Windows.Storage.StorageFile])
                ${'$'}stream = Await-Op (${'$'}file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
                ${'$'}decoder = Await-Op ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync(${'$'}stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
                ${'$'}bmp = Await-Op (${'$'}decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
                ${'$'}res = Await-Op (${'$'}engine.RecognizeAsync(${'$'}bmp)) ([Windows.Media.Ocr.OcrResult])
                [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
                Write-Output ${'$'}res.Text
            """.trimIndent()
            val proc = ProcessBuilder("powershell.exe", "-NoProfile", "-Command", script)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(30L, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                error("Windows OCR timed out after 30s")
            }
            val output = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
            val exit = proc.exitValue()
            if (exit != 0) error(output.ifBlank { "OCR failed with exit code $exit" })
            output
        }
    }
}
