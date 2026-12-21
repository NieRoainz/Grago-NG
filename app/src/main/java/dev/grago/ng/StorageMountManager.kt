package dev.grago.ng

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Ports the working Stryker shared-storage layout:
 * host /sdcard -> rootfs/sdcard and host /storage -> rootfs/storage.
 * The complete /storage tree preserves device-specific removable-volume names.
 */
object StorageMountManager {
    fun mountAccessibleStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -d "${'$'}ROOT" ] || { echo "Rootfs directory not found."; exit 2; }
            [ -e "${'$'}ROOT/bin/sh" ] || [ -e "${'$'}ROOT/usr/bin/env" ] || {
              echo "Selected directory does not look like a Linux rootfs."; exit 3;
            }
            mkdir -p /data/local/tmp
            touch "${'$'}TRACK"
            report=""
            available=0
            mount_one() {
              src="${'$'}1"; dst="${'$'}2"
              if [ ! -d "${'$'}src" ]; then
                report="${'$'}report\nUnavailable: ${'$'}src"
                return 0
              fi
              mkdir -p "${'$'}dst" || {
                report="${'$'}report\nFAILED to create: ${'$'}dst"
                return 0
              }
              if mountpoint -q "${'"${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ "${'
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}report\nFAILED: ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src -> ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}available" -eq 0 ]; then
              printf '%b\n' "${'
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}report\nFAILED: ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src -> ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}report"
              echo "No Android storage bind mount succeeded."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}report\nFAILED: ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src -> ${'
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}src" "${' '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst"; then
                available=1
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}dst" 2>/dev/null; then
                available=1
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }
            [ -d /sdcard ] && mount_one /sdcard "${'$'}ROOT/sdcard"
            [ -d /storage ] && mount_one /storage "${'$'}ROOT/storage"
            if [ -z "${'$'}report" ]; then
              echo "No accessible Android storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val normalized = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalized)
        val track = shellQuote(trackingFile(normalized))
        val script = """
            set -u
            ROOT=$root
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if mountpoint -q "${'$'}target" 2>/dev/null; then
                  if umount -l "${'$'}target"; then
                    echo "Unmounted: ${'$'}target"
                  else
                    echo "FAILED to unmount: ${'$'}target"
                    failed=1
                  fi
                fi
              fi
            done
            if [ "${'$'}failed" -eq 0 ]; then
              rm -f "${'$'}TRACK"
              echo "Grago-NG storage mounts cleaned up."
            fi
            exit "${'$'}failed"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-storage-$digest.mounts"
    }

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder("su", "-c", "echo $encoded | base64 -d | sh")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(30, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Storage operation timed out.")
            } else {
                RootResult(process.exitValue() == 0, output.trim().ifBlank { "No command output." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to run privileged storage operation.")
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
