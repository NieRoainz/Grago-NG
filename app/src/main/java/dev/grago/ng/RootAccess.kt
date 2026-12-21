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
            [ -d "${'" ] || { echo 'Directory does not exist or is inaccessible.'; exit 2; }
            [ -x "$p" ] || { echo 'Root cannot traverse this directory.'; exit 3; }
            if [ ! -e "$p/bin/sh" ] && [ ! -e "$p/usr/bin/env" ]; then
              echo 'Linux rootfs markers not found (expected bin/sh or usr/bin/env).'
              exit 4
            fi
            if grep -F " $p " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
}p" ] || { echo 'Directory does not exist or is inaccessible.'; exit 2; }
            [ -x "${'" ] || { echo 'Root cannot traverse this directory.'; exit 3; }
            if [ ! -e "$p/bin/sh" ] && [ ! -e "$p/usr/bin/env" ]; then
              echo 'Linux rootfs markers not found (expected bin/sh or usr/bin/env).'
              exit 4
            fi
            if grep -F " $p " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
}p" ] || { echo 'Root cannot traverse this directory.'; exit 3; }
            if [ ! -e "${'/bin/sh" ] && [ ! -e "$p/usr/bin/env" ]; then
              echo 'Linux rootfs markers not found (expected bin/sh or usr/bin/env).'
              exit 4
            fi
            if grep -F " $p " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
}p/bin/sh" ] && [ ! -e "${'/usr/bin/env" ]; then
              echo 'Linux rootfs markers not found (expected bin/sh or usr/bin/env).'
              exit 4
            fi
            if grep -F " $p " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
}p/usr/bin/env" ]; then
              echo 'Linux rootfs markers not found (expected bin/sh or usr/bin/env).'
              exit 4
            fi
            if grep -F " ${' " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
}p " /proc/mounts 2>/dev/null | grep -q 'noexec'; then
              echo 'Warning: containing mount may be noexec; chroot execution can fail.'
            fi
            echo 'Rootfs directory and basic Linux markers found.'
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
