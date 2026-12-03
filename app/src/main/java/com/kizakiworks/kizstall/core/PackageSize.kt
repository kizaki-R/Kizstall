package com.kizakiworks.kizstall.core

object PackageSize {

    /** The APKs that will be written: everything required plus what is ticked. */
    fun apkBytes(splits: List<SplitItem>, selected: Collection<String>): Long =
        splits.filter { it.required || it.entryName in selected }
            .sumOf { it.size.coerceAtLeast(0L) }
}
