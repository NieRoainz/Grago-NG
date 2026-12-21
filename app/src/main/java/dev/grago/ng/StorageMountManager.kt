package dev.grago.ng

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Implements the storage-bind portion of the Stryker OSS reference workflow.
 * All privileged scripts are base64-transported so user paths are never
 * interpolated into the su command line.
 */
object StorageMountManager {
    fun mountAccessibleStorage(rootfsPath: String): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        val root = shellQuote(rootfsPath.trimEnd('/').ifEmpty { "/" })
        val script = """
            set -eu
            ROOT=$root
            [ -d "${'$'}ROOT" ] || { echo "Rootfs directory not found."; exit 2; }
            [ -e "${'$'}ROOT/bin/sh" ] || [ -e "${'$'}ROOT/usr/bin/env" ] || {
              echo "Selected directory does not look like a Linux rootfs."; exit 3;
            }

            TRACK="/data/local/tmp/grago-ng-mounts"
            mkdir -p "${'$'}TRACK"
            touch "${'$'}TRACK"
            report=""
            mount_one() {
              src="${'$'}1"; dst="${'$'}2"
              [ -d "${'$'}src" ] || return 0
              mkdir -p "${'$'}dst"
              if grep -Fq " ${'$'}dst " /proc/mounts; then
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

            # Android shared internal storage, following the reference script.
            if [ -d /data/media/0 ]; then
              mount_one /data/media/0 "${'$'}ROOT/sdcard"
              mount_one /data/media/0 "${'$'}ROOT/storage/emulated/0"
            elif [ -d /storage/emulated/0 ]; then
              mount_one /storage/emulated/0 "${'$'}ROOT/sdcard"
              mount_one /storage/emulated/0 "${'$'}ROOT/storage/emulated/0"
            else
              report="${'$'}report\nInternal shared storage was not found."
            fi

            # Discover removable volumes dynamically; never hardcode a volume ID.
            if [ -d /mnt/media_rw ]; then
              for volume in /mnt/media_rw/*; do
                [ -d "${'$'}volume" ] || continue
                [ -r "${'$'}volume" ] || continue
                volume_id="${'"
                mount_one "${'$'}volume" "${'$'}ROOT/storage/${'$'}volume_id"
              done
            fi

            if [ -z "${'$'}report" ]; then
              echo "No accessible storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(): RootResult {
        val script = """
            set -u
            TRACK="/data/local/tmp/grago-ng-mounts"
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded."; exit 0; }
            failed=0
            while IFS= read -r target; do
              [ -n "${'$'}target" ] || continue
              if grep -Fq " ${'$'}target " /proc/mounts; then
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

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(
                script.toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP
            )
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
}{volume##*/}"
                mount_one "${'$'}volume" "${'$'}ROOT/storage/${'$'}volume_id"
              done
            fi

            if [ -z "${'$'}report" ]; then
              echo "No accessible storage locations were found."
              exit 4
            fi
            printf '%b\n' "${'$'}report"
        """.trimIndent()
        return runEncodedRootScript(script)
    }

    fun unmountSessionStorage(): RootResult {
        val script = """
            set -u
            TRACK="/data/local/tmp/grago-ng-mounts"
            [ -f "${'$'}TRACK" ] || { echo "No Grago-NG storage mounts are recorded."; exit 0; }
            failed=0
            while IFS= read -r target; do
              [ -n "${'$'}target" ] || continue
              if grep -Fq " ${'$'}target " /proc/mounts; then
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

    private fun runEncodedRootScript(script: String): RootResult {
        return try {
            val encoded = Base64.encodeToString(
                script.toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP
            )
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
