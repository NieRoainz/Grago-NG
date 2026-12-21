package dev.grago.ng

import android.content.Context
import android.os.StatFs
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class InstallProgress(val stage: String, val percent: Int)

object KaliRootfsInstaller {
    private const val BASE = "https://kali.download/nethunter-images/current/rootfs/"

    fun install(
        context: Context,
        variant: KaliVariant,
        destination: String,
        onProgress: (InstallProgress) -> Unit
    ): RootResult {
        if (!destination.startsWith("/") || destination.contains('\u0000')) {
            return RootResult(false, "Installation destination must be an absolute path.")
        }
        val arch = KaliRootfsCatalog.architecture()
        val expected = KaliRootfsCatalog.sha256(variant)
            ?: return RootResult(false, "This device architecture is not supported.")
        val fileName = "kali-nethunter-rootfs-${variant.name.lowercase(Locale.ROOT)}-$arch.tar.xz"
        val url = BASE + fileName
        val dest = destination.trimEnd('/').ifEmpty { "/" }
        if (dest == "/" || dest == "/data" || dest == "/data/local") {
            return RootResult(false, "Choose a dedicated rootfs directory, not a system parent directory.")
        }
        val staging = "$dest.grago-installing"
        val destQ = shellQuote(dest)
        val stageQ = shellQuote(staging)
        val downloadDir = File(context.getExternalFilesDir("rootfs-downloads") ?: context.cacheDir, "grago-ng")
        if (!downloadDir.exists() && !downloadDir.mkdirs()) {
            return RootResult(false, "Cannot create the temporary download directory.")
        }
        val archive = File(downloadDir, fileName)
        val partial = File(downloadDir, "$fileName.part")
        try {
            if (Thread.currentThread().isInterrupted) return RootResult(false, "Installation cancelled.")
            val requiredKiB = when (variant) {
            KaliVariant.FULL -> 8L * 1024 * 1024
            KaliVariant.MINIMAL -> 2L * 1024 * 1024
            KaliVariant.NANO -> 3L * 1024 * 1024
        }
        val preflight = """
            set -e
            command -v tar >/dev/null 2>&1 || { echo 'tar is unavailable on this Android build'; exit 10; }
            parent=$(dirname $destQ)
            mkdir -p "${'$'}parent"
            [ ! -e $destQ ] || { echo 'Destination already exists. Choose another path; existing data was not changed.'; exit 11; }
            [ ! -e $stageQ ] || { echo 'An incomplete staging directory already exists. Inspect it before retrying.'; exit 12; }
            mkdir -p $stageQ
            avail=$(df -Pk "${'$'}parent" | awk 'NR==2 {print ${'$'}4}')
            [ -n "${'$'}avail" ] || exit 13
            required=$requiredKiB
            [ "${'$'}avail" -ge "${'$'}required" ] || {
              echo "Not enough destination space. Need ${'$'}required KiB, available ${'$'}avail KiB."
              exit 14
            }
            echo "Destination filesystem available: ${'$'}avail KiB"
        """.trimIndent()
        val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}avail" ] || exit 13
                required=$requiredKiB
                [ "${'
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}avail" -ge "${'
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}required" ] || { echo "Not enough destination space. Need at least ${'
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}required KiB, available ${'
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}avail KiB."; exit 14; }
                echo "Destination filesystem available: ${'
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}avail KiB"
            """.trimIndent()
            val check = runRoot(preflight)
            if (!check.success) return check

            val fs = StatFs(downloadDir.absolutePath)
            val minDownloadSpace = when (variant) {
                KaliVariant.FULL -> 2_100_000_000L
                KaliVariant.MINIMAL -> 180_000_000L
                KaliVariant.NANO -> 250_000_000L
            }
            if (fs.availableBytes < minDownloadSpace) {
                cleanupStage(staging)
                return RootResult(false, "Not enough free space for the archive download. Free at least ${minDownloadSpace / 1_000_000_000.0} GB.")
            }

            onProgress(InstallProgress("Downloading Kali ${variant.label}…", 0))
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Grago-NG/0.2")
            }
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP ${connection.responseCode}.")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled.")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            val percent = if (total > 0) ((received * 100) / total).toInt().coerceIn(0, 100) else 0
                            onProgress(InstallProgress("Downloading Kali ${variant.label}…", percent))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (partial.length() == 0L) throw IllegalStateException("The downloaded archive is empty.")
            if (archive.exists() && !archive.delete()) throw IllegalStateException("Cannot replace temporary archive.")
            if (!partial.renameTo(archive)) throw IllegalStateException("Cannot finalize downloaded archive.")

            onProgress(InstallProgress("Verifying SHA-256…", 0))
            val actual = sha256(archive)
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw SecurityException("SHA-256 verification failed. The archive was deleted.")
            }
            onProgress(InstallProgress("Checksum verified. Extracting rootfs…", -1))

            val process = ProcessBuilder("su", "-c", "exec tar -xpf - -C $stageQ")
                .redirectErrorStream(true)
                .start()
            val outputText = StringBuilder()
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> synchronized(outputText) { outputText.append(line).append('\n') } }
                }
            }.apply { isDaemon = true; start() }

            try {
                XZInputStream(BufferedInputStream(archive.inputStream())).use { xz ->
                    process.outputStream.use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Extraction cancelled.")
                            val count = xz.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            copied += count
                            if (copied % (64L * 1024 * 1024) < buffer.size) {
                                onProgress(InstallProgress("Extracting rootfs… ${copied / (1024 * 1024)} MiB written", -1))
                            }
                        }
                    }
                }
                if (!process.waitFor(30, TimeUnit.MINUTES)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Rootfs extraction timed out.")
                }
                reader.join(2_000)
                if (process.exitValue() != 0) {
                    val detail = synchronized(outputText) { outputText.toString().trim() }
                    throw IllegalStateException("tar extraction failed: ${detail.ifBlank { "exit ${process.exitValue()}" }}")
                }
            } catch (t: Throwable) {
                process.destroyForcibly()
                throw t
            }

            val finishScript = """
                set -e
                [ -x $stageQ/bin/sh ] || [ -x $stageQ/usr/bin/env ] || { echo 'Extracted archive is missing Linux rootfs markers'; exit 20; }
                mv $stageQ $destQ
                echo 'Kali rootfs installed successfully.'
            """.trimIndent()
            val finish = runRoot(finishScript)
            if (!finish.success) throw IllegalStateException(finish.output)
            archive.delete()
            onProgress(InstallProgress("Installation complete", 100))
            return RootResult(true, "Kali ${variant.label} installed at $dest")
        } catch (e: InterruptedException) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Installation cancelled.")
        } catch (e: Exception) {
            partial.delete()
            cleanupStage(staging)
            return RootResult(false, e.message ?: "Kali installation failed.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Verification cancelled.")
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStage(path: String) {
        runRoot("if [ -d ${shellQuote(path)} ]; then rm -rf ${shellQuote(path)}; fi")
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val done = process.waitFor(30, TimeUnit.SECONDS)
            if (!done) {
                process.destroyForcibly()
                RootResult(false, "Root operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "Root operation ${if (process.exitValue() == 0) "completed" else "failed"}." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute root command.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
