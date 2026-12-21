package dev.grago.ng

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Optional Android shared-storage bind mounts.
 * Binding the complete host /storage tree preserves device-specific removable-volume names.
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
            mount_one() {
              src="${'$'}1"
              dst="${'$'}2"
              if [ ! -d "${'$'}src" ]; then
                report="${'$'}report\nUnavailable: ${'$'}src"
                return 0
              fi
              mkdir -p "${'$'}dst" || {
                report="${'$'}report\nFAILED to create: ${'$'}dst"
                return 0
              }
              if awk -v p="${'$'}dst" '$2 == p {found=1} END {exit !found}' /proc/mounts; then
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
            if [ -d /data/media/0 ]; then
              mount_one /data/media/0 "${'$'}ROOT/sdcard"
            elif [ -d /storage/emulated/0 ]; then
              mount_one /storage/emulated/0 "${'$'}ROOT/sdcard"
            else
              report="${'$'}report\nInternal shared storage not found."
            fi
            if [ -d /storage ]; then
              mount_one /storage "${'$'}ROOT/storage"
            else
              report="${'$'}report\nAndroid /storage directory not found."
            fi
            if [ -z "${'$'}report" ]; then
              echo "No accessible storage locations were found."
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
        val track = shellQuote(trackingFile(rootfsPath.trimEnd('/').ifEmpty { "/" }))
        val script = """
            set -u
            TRACK=$track
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded for this rootfs."; exit 0; }
            failed=0
            while IFS= read -r target; do
              [ -n "${'$'}target" ] || continue
              if awk -v p="${'$'}target" '$2 == p {found=1} END {exit !found}' /proc/mounts; then
                if umount "${'$'}target"; then
                  echo "Unmounted: ${'$'}target"
                else
                  echo "FAILED to unmount: ${'$'}target"
                  failed=1
                fi
              fi
            done < "${'$'}TRACK"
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
