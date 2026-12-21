package dev.grago.ng

import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object RootSessionManager {
    @Volatile private var process: Process? = null
    @Volatile private var writer: BufferedWriter? = null

    @Synchronized
    fun isRunning(): Boolean = process?.isAlive == true

    @Synchronized
    fun start(rootfsPath: String, onOutput: (String) -> Unit, onExit: (Int) -> Unit): RootResult {
        if (!rootfsPath.startsWith("/") || rootfsPath.contains('\u0000')) {
            return RootResult(false, "Rootfs path must be absolute.")
        }
        if (isRunning()) return RootResult(false, "A Grago-NG Linux session is already running.")
        val normalizedRoot = rootfsPath.trimEnd('/').ifEmpty { "/" }
        val root = shellQuote(normalizedRoot)
        val track = shellQuote(trackingFile(normalizedRoot))
        val script = """
            ROOT=$root
            TRACK=$track
            mkdir -p /data/local/tmp
            touch "${'$'}TRACK"
            [ -d "${'$'}ROOT" ] || { echo "Rootfs directory not found."; exit 2; }
            [ -x "${'$'}ROOT/bin/bash" ] || [ -x "${'$'}ROOT/bin/sh" ] || {
              echo "No executable shell found in this rootfs."; exit 3;
            }
            command -v chroot >/dev/null 2>&1 || { echo "Android chroot command is unavailable."; exit 4; }
            mount_target() {
              src="${'$'}1"; dst="${'$'}2"; type="${'$'}3"
              mkdir -p "${'$'}dst" || return 1
              if awk -v p="${'$'}dst" '$2 == p {found=1} END {exit !found}' /proc/mounts; then return 0; fi
              if [ "${'$'}type" = "bind" ]; then
                mount --bind "${'$'}src" "${'$'}dst" || return 1
              else
                mount -t "${'$'}type" "${'$'}type" "${'$'}dst" || return 1
              fi
              printf '%s\n' "${'$'}dst" >> "${'$'}TRACK"
            }
            cleaned=0
            cleanup_mounts() {
              [ "${' in "${'$'}ROOT/sys" "${'$'}ROOT/proc" "${'$'}ROOT/dev/pts" "${'$'}ROOT/dev"; do
                if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                  umount "${'$'}target" 2>/dev/null || echo "Warning: could not unmount ${'$'}target"
                fi
              done
              : > "${'$'}TRACK"
            }
            trap cleanup_mounts EXIT HUP INT TERM
            mount_target /dev "${' { echo "Failed to mount /dev"; cleanup_mounts; exit 5; }
            mount_target /dev/pts "${'$'}ROOT/dev/pts" bind || { echo "Failed to mount /dev/pts"; cleanup_mounts; exit 6; }
            mount_target proc "${'$'}ROOT/proc" proc || { echo "Failed to mount /proc"; cleanup_mounts; exit 7; }
            mount_target sysfs "${'$'}ROOT/sys" sysfs || { echo "Failed to mount /sys"; cleanup_mounts; exit 8; }
            echo "Grago-NG: entering Linux rootfs."
            if [ -x "${'$'}ROOT/bin/bash" ]; then
              if command -v script >/dev/null 2>&1; then
                script -q -c "chroot \"${'$'}ROOT\" /bin/bash -l" /dev/null
              else
                chroot "${'$'}ROOT" /bin/bash -l
              fi
            else
              chroot "${'$'}ROOT" /bin/sh -l
            fi
            status=${'$'}?
            cleanup_mounts
            echo "Grago-NG: Linux session stopped (${'$'}status)."
            exit "${'$'}status"
        """.trimIndent()
        return try {
            val p = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            process = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))
            Thread {
                try {
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach { onOutput(it) } }
                } catch (e: Exception) {
                    onOutput("Output stream: ${e.message}")
                }
            }.apply { isDaemon = true; start() }
            Thread {
                val code = try { p.waitFor() } catch (_: InterruptedException) { -1 }
                synchronized(this) {
                    if (process === p) {
                        process = null
                        writer = null
                    }
                }
                onExit(code)
            }.apply { isDaemon = true; start() }
            RootResult(true, "Linux session process started.")
        } catch (e: Exception) {
            process = null
            writer = null
            RootResult(false, e.message ?: "Unable to start Linux session.")
        }
    }

    @Synchronized
    fun send(command: String): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write(command)
            active.newLine()
            active.flush()
            RootResult(true, "Command sent.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to write to Linux session.")
        }
    }

    @Synchronized
    fun stop(): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write("exit")
            active.newLine()
            active.flush()
            RootResult(true, "Exit command sent. Mounts will be cleaned up when the shell exits.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to stop Linux session.")
        }
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-session-$digest.mounts"
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}cleaned" -eq 0 ] || return 0
              cleaned=1
              for target in "${'$'}ROOT/sys" "${'$'}ROOT/proc" "${'$'}ROOT/dev/pts" "${'$'}ROOT/dev"; do
                if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                  umount "${'$'}target" 2>/dev/null || echo "Warning: could not unmount ${'$'}target"
                fi
              done
              : > "${'$'}TRACK"
            }
            mount_target /dev "${'$'}ROOT/dev" bind || { echo "Failed to mount /dev"; cleanup_mounts; exit 5; }
            mount_target /dev/pts "${'$'}ROOT/dev/pts" bind || { echo "Failed to mount /dev/pts"; cleanup_mounts; exit 6; }
            mount_target proc "${'$'}ROOT/proc" proc || { echo "Failed to mount /proc"; cleanup_mounts; exit 7; }
            mount_target sysfs "${'$'}ROOT/sys" sysfs || { echo "Failed to mount /sys"; cleanup_mounts; exit 8; }
            echo "Grago-NG: entering Linux rootfs."
            if [ -x "${'$'}ROOT/bin/bash" ]; then
              if command -v script >/dev/null 2>&1; then
                script -q -c "chroot \"${'$'}ROOT\" /bin/bash -l" /dev/null
              else
                chroot "${'$'}ROOT" /bin/bash -l
              fi
            else
              chroot "${'$'}ROOT" /bin/sh -l
            fi
            status=${'$'}?
            cleanup_mounts
            echo "Grago-NG: Linux session stopped (${'$'}status)."
            exit "${'$'}status"
        """.trimIndent()
        return try {
            val p = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            process = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))
            Thread {
                try {
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach { onOutput(it) } }
                } catch (e: Exception) {
                    onOutput("Output stream: ${e.message}")
                }
            }.apply { isDaemon = true; start() }
            Thread {
                val code = try { p.waitFor() } catch (_: InterruptedException) { -1 }
                synchronized(this) {
                    if (process === p) {
                        process = null
                        writer = null
                    }
                }
                onExit(code)
            }.apply { isDaemon = true; start() }
            RootResult(true, "Linux session process started.")
        } catch (e: Exception) {
            process = null
            writer = null
            RootResult(false, e.message ?: "Unable to start Linux session.")
        }
    }

    @Synchronized
    fun send(command: String): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write(command)
            active.newLine()
            active.flush()
            RootResult(true, "Command sent.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to write to Linux session.")
        }
    }

    @Synchronized
    fun stop(): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write("exit")
            active.newLine()
            active.flush()
            RootResult(true, "Exit command sent. Mounts will be cleaned up when the shell exits.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to stop Linux session.")
        }
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-session-$digest.mounts"
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}ROOT/dev" bind || { echo "Failed to mount /dev"; cleanup_mounts; exit 5; }
            mount_target /dev/pts "${'$'}ROOT/dev/pts" bind || { echo "Failed to mount /dev/pts"; cleanup_mounts; exit 6; }
            mount_target proc "${'$'}ROOT/proc" proc || { echo "Failed to mount /proc"; cleanup_mounts; exit 7; }
            mount_target sysfs "${'$'}ROOT/sys" sysfs || { echo "Failed to mount /sys"; cleanup_mounts; exit 8; }
            echo "Grago-NG: entering Linux rootfs."
            if [ -x "${'$'}ROOT/bin/bash" ]; then
              if command -v script >/dev/null 2>&1; then
                script -q -c "chroot \"${'$'}ROOT\" /bin/bash -l" /dev/null
              else
                chroot "${'$'}ROOT" /bin/bash -l
              fi
            else
              chroot "${'$'}ROOT" /bin/sh -l
            fi
            status=${'$'}?
            cleanup_mounts
            echo "Grago-NG: Linux session stopped (${'$'}status)."
            exit "${'$'}status"
        """.trimIndent()
        return try {
            val p = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            process = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))
            Thread {
                try {
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach { onOutput(it) } }
                } catch (e: Exception) {
                    onOutput("Output stream: ${e.message}")
                }
            }.apply { isDaemon = true; start() }
            Thread {
                val code = try { p.waitFor() } catch (_: InterruptedException) { -1 }
                synchronized(this) {
                    if (process === p) {
                        process = null
                        writer = null
                    }
                }
                onExit(code)
            }.apply { isDaemon = true; start() }
            RootResult(true, "Linux session process started.")
        } catch (e: Exception) {
            process = null
            writer = null
            RootResult(false, e.message ?: "Unable to start Linux session.")
        }
    }

    @Synchronized
    fun send(command: String): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write(command)
            active.newLine()
            active.flush()
            RootResult(true, "Command sent.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to write to Linux session.")
        }
    }

    @Synchronized
    fun stop(): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write("exit")
            active.newLine()
            active.flush()
            RootResult(true, "Exit command sent. Mounts will be cleaned up when the shell exits.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to stop Linux session.")
        }
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-session-$digest.mounts"
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
}cleaned" -eq 0 ] || return 0
              cleaned=1
              for target in "${'$'}ROOT/sys" "${'$'}ROOT/proc" "${'$'}ROOT/dev/pts" "${'$'}ROOT/dev"; do
                if grep -Fqx "${'$'}target" "${'$'}TRACK"; then
                  umount "${'$'}target" 2>/dev/null || echo "Warning: could not unmount ${'$'}target"
                fi
              done
              : > "${'$'}TRACK"
            }
            mount_target /dev "${'$'}ROOT/dev" bind || { echo "Failed to mount /dev"; cleanup_mounts; exit 5; }
            mount_target /dev/pts "${'$'}ROOT/dev/pts" bind || { echo "Failed to mount /dev/pts"; cleanup_mounts; exit 6; }
            mount_target proc "${'$'}ROOT/proc" proc || { echo "Failed to mount /proc"; cleanup_mounts; exit 7; }
            mount_target sysfs "${'$'}ROOT/sys" sysfs || { echo "Failed to mount /sys"; cleanup_mounts; exit 8; }
            echo "Grago-NG: entering Linux rootfs."
            if [ -x "${'$'}ROOT/bin/bash" ]; then
              if command -v script >/dev/null 2>&1; then
                script -q -c "chroot \"${'$'}ROOT\" /bin/bash -l" /dev/null
              else
                chroot "${'$'}ROOT" /bin/bash -l
              fi
            else
              chroot "${'$'}ROOT" /bin/sh -l
            fi
            status=${'$'}?
            cleanup_mounts
            echo "Grago-NG: Linux session stopped (${'$'}status)."
            exit "${'$'}status"
        """.trimIndent()
        return try {
            val p = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            process = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))
            Thread {
                try {
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach { onOutput(it) } }
                } catch (e: Exception) {
                    onOutput("Output stream: ${e.message}")
                }
            }.apply { isDaemon = true; start() }
            Thread {
                val code = try { p.waitFor() } catch (_: InterruptedException) { -1 }
                synchronized(this) {
                    if (process === p) {
                        process = null
                        writer = null
                    }
                }
                onExit(code)
            }.apply { isDaemon = true; start() }
            RootResult(true, "Linux session process started.")
        } catch (e: Exception) {
            process = null
            writer = null
            RootResult(false, e.message ?: "Unable to start Linux session.")
        }
    }

    @Synchronized
    fun send(command: String): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write(command)
            active.newLine()
            active.flush()
            RootResult(true, "Command sent.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to write to Linux session.")
        }
    }

    @Synchronized
    fun stop(): RootResult {
        val active = writer ?: return RootResult(false, "No running Linux session.")
        return try {
            active.write("exit")
            active.newLine()
            active.flush()
            RootResult(true, "Exit command sent. Mounts will be cleaned up when the shell exits.")
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to stop Linux session.")
        }
    }

    private fun trackingFile(rootfsPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rootfsPath.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "/data/local/tmp/grago-ng-session-$digest.mounts"
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
