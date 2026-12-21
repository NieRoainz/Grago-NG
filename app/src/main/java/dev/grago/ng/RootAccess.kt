package dev.grago.ng

import java.util.concurrent.TimeUnit

data class RootResult(val success: Boolean, val output: String)

object RootAccess {
    fun check(): RootResult = runRoot("id -u")

    fun validateRootfs(path: String): RootResult {
        if (!path.startsWith("/") || path.contains('\u0000')) {
            return RootResult(false, "Enter a valid absolute path.")
        }
        val quoted = "'" + path.replace("'", "'\\''") + "'"
        val script = """
            p=$quoted
            [ -d "\${'$'}p" ] || { echo 'Directory does not exist or is inaccessible.'; exit 2; }
            [ -x "\${'$'}p" ] || { echo 'Root cannot traverse this directory.'; exit 3; }
            if [ ! -x "${'$'}p/bin/sh" ]; then
              echo 'An executable /bin/sh is required for a chroot session.'
              exit 4
            fi
            command -v chroot >/dev/null 2>&1 || { echo 'Android chroot command is unavailable.'; exit 5; }
            if ! chroot "${'$'}p" /bin/sh -c 'exit 0' >/dev/null 2>&1; then
              echo 'Rootfs shell cannot execute. Check architecture, dynamic linker, permissions, and noexec mount options.'
              exit 6
            fi
            echo 'Rootfs shell executed successfully inside chroot.'
        """.trimIndent()
        return runRoot(script)
    }

    private fun runRoot(command: String): RootResult {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val completed = process.waitFor(10, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                RootResult(false, "Root command timed out.")
            } else {
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                val ok = process.exitValue() == 0
                RootResult(ok, output.ifBlank { if (ok) "Root command succeeded." else "Root command failed." })
            }
        } catch (e: Exception) {
            RootResult(false, e.message ?: "Unable to execute su.")
        }
    }
}
