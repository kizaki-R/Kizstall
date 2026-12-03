package com.kizakiworks.kizstall.core

/**
 * Which processor build an install is about to put on the device, so the user can
 * see "64-bit · arm64-v8a" before committing to it.
 *
 * [abis] is empty when there is nothing to choose between: a bare APK with no native
 * libraries, or a split package that ships no per-ABI split.
 */
data class ArchSpec(val abis: List<String>) {

    /** The build Android would actually run: the device's first preference among [abis]. */
    fun runningAbi(deviceAbis: List<String>): String? = deviceAbis.firstOrNull { it in abis }

    /** True when there are native builds and this device can run none of them. */
    fun unsupported(deviceAbis: List<String>): Boolean = abis.isNotEmpty() && runningAbi(deviceAbis) == null

    companion object {
        private val SIXTY_FOUR = setOf("arm64-v8a", "x86_64", "mips64", "riscv64")

        fun is64Bit(abi: String): Boolean = abi in SIXTY_FOUR

        /**
         * Split names spell ABIs with underscores (`arm64_v8a`); Android spells them with
         * hyphens, except `x86_64`, whose underscore is part of the real name.
         */
        fun abiName(config: String): String =
            if (config == "x86_64") config else config.replace('_', '-')

        /** What would be installed if [entries] (plus anything required) were chosen from [info]. */
        fun of(info: ArchiveInfo, entries: Collection<String>): ArchSpec =
            if (info.format == ArchiveFormat.APK) ArchSpec(info.nativeAbis)
            else ArchSpec(
                info.splits
                    .filter { it.category == SplitCategory.ABI && (it.required || it.entryName in entries) }
                    .mapNotNull { it.config?.let(::abiName) }
                    .sorted()
            )
    }
}
