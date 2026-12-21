package dev.grago.ng

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Optional Android shared-storage bind mounts.
 * Binding all of /storage preserves whatever removable-volume names Android assigns on each device.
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
            [ -e "${'$'}ROOT/bin/sh" ] || { echo "Linux rootfs marker /bin/sh not found."; exit 3; }
            mkdir -p /data/local/tmp
            touch "${'$'}TRACK"
            report=""
            created=0
            existing=0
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
              if awk -v p="${'$'}dst" '$2 == p {found=1} END {exit !found}' /proc/mounts; then
                existing=$((existing + 1))
                report="${'$'}report\nAlready mounted: ${'$'}src -> ${'$'}dst"
                return 0
              fi
              if mount --bind "${'$'}src" "${'$'}dst"; then
                printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
                created=$((created + 1))
                report="${'$'}report\nMounted: ${'$'}src -> ${'$'}dst"
              else
                report="${'$'}report\nFAILED: ${'$'}src -> ${'$'}dst"
              fi
            }

            # Mount /storage first, then /sdcard. This preserves external IDs and
            # allows /sdcard symlinks into /storage/emulated/0 to resolve correctly.
            mount_one /storage "${'$'}ROOT/storage"
            if [ -d /data/media/0 ]; then
              mount_one /data/media/0 "${'$'}ROOT/sdcard"
            elif [ -d /storage/emulated/0 ]; then
              mount_one /storage/emulated/0 "${'$'}ROOT/sdcard"
            else
              report="${'$'}report\nInternal shared storage not found."
            fi

            if [ "${'$'}created" -eq 0 ] && [ "${'$'}existing" -eq 0 ]; then
              printf '%b\n' "${'$'}report"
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
            # /sdcard may be nested below /storage, so unmount it first.
            for target in "${'$'}ROOT/sdcard" "${'$'}ROOT/storage"; do
              if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                if awk -v p="${'$'}target" '$2 == p {found=1} END {exit !found}' /proc/mounts; then
                  if umount "${'$'}target"; then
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
