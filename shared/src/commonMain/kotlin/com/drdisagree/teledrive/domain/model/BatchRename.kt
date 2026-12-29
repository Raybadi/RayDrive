package com.drdisagree.teledrive.domain.model

/**
 * Names for many files at once. [pattern] may hold {name}, {n}, {date} and their Indonesian
 * spellings; the extension always stays. With [find] set, that text is replaced in each name
 * instead.
 */
data class BatchRename(
    val pattern: String = "{name}",
    val start: Int = 1,
    val find: String = "",
    val replaceWith: String = ""
) {

    /** [dates] gives the yyyy-MM-dd day of a file. Files whose name would not change are left out. */
    fun plan(files: List<DriveFile>, dates: (DriveFile) -> String): Map<String, String> {
        val digits = (start + files.size - 1).coerceAtLeast(0).toString().length.coerceAtLeast(MIN_DIGITS)
        return files.mapIndexedNotNull { index, file ->
            val extension = file.name.substringAfterLast('.', "").takeIf { '.' in file.name.drop(1) }.orEmpty()
            val base = if (extension.isEmpty()) file.name else file.name.dropLast(extension.length + 1)
            val renamed = if (find.isNotEmpty()) {
                base.replace(find, replaceWith, ignoreCase = true)
            } else {
                TOKEN.replace(pattern) { token ->
                    when (token.groupValues[1].lowercase()) {
                        "name", "nama" -> base
                        "date", "tanggal" -> dates(file)
                        else -> (start + index).toString().padStart(digits, '0')
                    }
                }
            }.trim()
            val name = if (extension.isEmpty()) renamed else "$renamed.$extension"
            if (renamed.isEmpty() || name == file.name) null else file.id to name
        }.toMap()
    }

    /** Without a number or the old name every file would end up with the same one. */
    val tellsApart: Boolean
        get() = find.isNotEmpty() || TOKEN.findAll(pattern).any { it.groupValues[1].lowercase() !in DATE_TOKENS }

    private companion object {
        const val MIN_DIGITS = 2
        val DATE_TOKENS = setOf("date", "tanggal")
        val TOKEN = Regex("\\{(name|nama|n|date|tanggal)\\}", RegexOption.IGNORE_CASE)
    }
}
