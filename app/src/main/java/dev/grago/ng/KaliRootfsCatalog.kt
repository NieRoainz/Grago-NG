package dev.grago.ng

import android.os.Build

enum class KaliVariant(val label: String, val archiveSize: String, val fileName: String) {
    FULL("Full", "about 1.7 GiB", "kali-nethunter-rootfs-full"),
    MINIMAL("Minimal", "about 120 MiB", "kali-nethunter-rootfs-minimal"),
    NANO("Nano", "about 170 MiB", "kali-nethunter-rootfs-nano")
}

object KaliRootfsCatalog {
    const val RELEASE = "Kali NetHunter current"
    private const val BASE_URL = "https://kali.download/nethunter-images/current/rootfs/"

    fun architecture(): String = when {
        Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" } -> "arm64"
        Build.SUPPORTED_32_BIT_ABIS.any { it == "armeabi-v7a" || it == "armeabi" } -> "armhf"
        else -> "unsupported"
    }

    fun downloadUrl(variant: KaliVariant): String? {
        val arch = architecture()
        if (arch == "unsupported") return null
        return BASE_URL + variant.fileName + "-$arch.tar.xz"
    }

    fun sha256(variant: KaliVariant): String? = when (architecture()) {
        "arm64" -> when (variant) {
            KaliVariant.FULL -> "cc677eac68d6699873b1d617dda2957506665e71f9910923584248c80e1ec007"
            KaliVariant.MINIMAL -> "96aeced81a857a987715a14417af05c2934e3e19052d6151c398a1c215448b60"
            KaliVariant.NANO -> "4fe2db857e2b3a7924e7e53059813c475fa461e0747de313f87272a049a08484"
        }
        "armhf" -> when (variant) {
            KaliVariant.FULL -> "a66efc85f9ae705cbc990f308975a43575d8f72f57b0c415328c6ad14fddb2c5"
            KaliVariant.MINIMAL -> "a361dca67700a6a54bbd25a2e219903eddf0cfbfdce5008ed8b2aab63ded7a31"
            KaliVariant.NANO -> "d4e71533880119fb2a5d8ba98832b5c8c893ccc6865a1a6776ecf1ef494ba90a"
        }
        else -> null
    }
}
