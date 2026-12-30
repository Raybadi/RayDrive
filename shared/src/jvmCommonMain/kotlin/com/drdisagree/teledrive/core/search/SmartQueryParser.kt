package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.core.search.SmartQuery.Clue
import com.drdisagree.teledrive.core.search.SmartQuery.Kind
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SortDirection
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Reads everyday Indonesian and English such as "foto bulan lalu di atas 10 MB" without any
 * network. Whatever it does not understand stays a plain search word, and text in quotes is never
 * interpreted.
 */
class SmartQueryParser(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis
) {

    fun parse(text: String): SmartQuery = Reading(text.trim()).run()

    private inner class Reading(private val original: String) {
        private val today: LocalDate = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        private var rest = " $original "
        private val clues = mutableListOf<Clue>()
        private var filter = ContentFilter()
        private var sort: Pair<FileSortField, SortDirection>? = null

        fun run(): SmartQuery {
            val quoted = mutableListOf<String>()
            rest = QUOTED.replace(rest) { quoted += it.groupValues[1].trim(); " " }
            tags()
            sizes()
            dates()
            statuses()
            sorts()
            types()
            val words = rest.split(WORD_BREAK).map { it.trim(*EDGE) }
                .filter { it.isNotEmpty() && it.lowercase() !in FILLER }
            return SmartQuery(
                filter = filter.copy(
                    terms = quoted.filter { it.isNotEmpty() } + words,
                    literalName = original.trim('"').takeIf { it.isNotEmpty() && clues.isNotEmpty() }
                ),
                understood = clues,
                sortField = sort?.first,
                sortDirection = sort?.second
            )
        }

        private fun take(kind: Kind, pattern: Regex, use: (MatchResult) -> Boolean): Boolean {
            val match = pattern.find(rest) ?: return false
            if (!use(match)) return false
            clues += Clue(kind, match.value.trim())
            rest = rest.removeRange(match.range).let { it.take(match.range.first) + "  " + it.drop(match.range.first) }
            return true
        }

        private fun tags() {
            while (take(Kind.TAG, TAG) { match ->
                    val name = match.groupValues[1].ifEmpty { match.groupValues[2] }.replace('_', ' ')
                    filter = filter.copy(tags = filter.tags + name)
                    true
                }) Unit
        }

        private fun sizes() {
            take(Kind.SIZE, SIZE_ABOVE) { match ->
                filter = filter.copy(minSizeBytes = bytes(match) ?: return@take false)
                true
            }
            take(Kind.SIZE, SIZE_BELOW) { match ->
                filter = filter.copy(maxSizeBytes = bytes(match) ?: return@take false)
                true
            }
            if (filter.minSizeBytes == null) {
                take(Kind.SIZE, SIZE_LARGE) {
                    filter = filter.copy(minSizeBytes = LARGE_BYTES)
                    true
                }
            }
        }

        private fun bytes(match: MatchResult): Long? {
            val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val unit = when (match.groupValues[2].lowercase().first()) {
                'k' -> 1L shl 10
                'm' -> 1L shl 20
                'g' -> 1L shl 30
                else -> 1L shl 40
            }
            return (amount * unit).toLong()
        }

        private fun dates() {
            val found = take(Kind.DATE, SPAN) { match -> span(match) } ||
                    take(Kind.DATE, BOUND) { match -> bound(match) } ||
                    take(Kind.DATE, AGO) { match -> ago(match) } ||
                    take(Kind.DATE, FULL_DATE) { match ->
                        val day = match.groupValues[1].toInt()
                        val month = month(match.groupValues[2]) ?: return@take false
                        val date = date(match.groupValues[3].toInt(), month, day) ?: return@take false
                        between(date, date.plusDays(1))
                    } ||
                    take(Kind.DATE, MONTH_YEAR) { match ->
                        val name = match.groupValues[1].ifEmpty { match.groupValues[3] }
                        val month = month(name) ?: return@take false
                        monthOf(match.groupValues[2].toIntOrNull(), month)
                    } ||
                    take(Kind.DATE, YEAR) { match -> yearOf(match.groupValues[1].toInt()) }
            if (!found) NAMED_SPANS.any { (pattern, range) ->
                take(Kind.DATE, pattern) { range(today).let { (from, to) -> between(from, to) } }
            }
        }

        private fun span(match: MatchResult): Boolean {
            val amount = match.groupValues.drop(1).firstNotNullOfOrNull { it.toLongOrNull() } ?: return false
            val unit = match.groupValues.drop(1).lastOrNull { it.isNotEmpty() && it.toLongOrNull() == null } ?: return false
            return between(back(amount, unit) ?: return false, today.plusDays(1))
        }

        private fun ago(match: MatchResult): Boolean {
            val amount = match.groupValues[1].toLongOrNull() ?: return false
            val unit = match.groupValues[2].lowercase()
            val from = back(amount, unit) ?: return false
            return when (unitOf(unit)) {
                'd' -> between(from, from.plusDays(1))
                'w' -> between(monday(from), monday(from).plusWeeks(1))
                'm' -> between(from.withDayOfMonth(1), from.withDayOfMonth(1).plusMonths(1))
                else -> yearOf(from.year)
            }
        }

        private fun bound(match: MatchResult): Boolean {
            val before = match.groupValues[1].lowercase() in BEFORE_WORDS
            val month = match.groupValues[2].takeIf { it.isNotEmpty() }?.let { month(it) ?: return false }
            val year = match.groupValues[3].toInt()
            val start = LocalDate.of(year, month ?: 1, 1)
            filter = if (before) {
                filter.copy(createdBefore = start.millis())
            } else {
                filter.copy(createdAfter = start.millis())
            }
            return true
        }

        private fun yearOf(year: Int): Boolean =
            between(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1))

        /** A month without a year is its latest occurrence. */
        private fun monthOf(year: Int?, month: Int): Boolean {
            val start = LocalDate.of(year ?: if (month > today.monthValue) today.year - 1 else today.year, month, 1)
            return between(start, start.plusMonths(1))
        }

        private fun between(from: LocalDate, until: LocalDate): Boolean {
            filter = filter.copy(createdAfter = from.millis(), createdBefore = until.millis())
            return true
        }

        private fun back(amount: Long, unit: String): LocalDate? {
            if (amount !in 1..MAX_BACK) return null
            return when (unitOf(unit)) {
                'd' -> today.minusDays(amount)
                'w' -> today.minusWeeks(amount)
                'm' -> today.minusMonths(amount)
                else -> today.minusYears(amount)
            }
        }

        private fun date(year: Int, month: Int, day: Int): LocalDate? =
            runCatching { LocalDate.of(year, month, day) }.getOrNull()

        private fun LocalDate.millis(): Long = atStartOfDay(zone).toInstant().toEpochMilli()

        private fun statuses() {
            take(Kind.STATUS, NOT_BACKED_UP) {
                filter = filter.copy(notBackedUpOnly = true)
                true
            }
            take(Kind.STATUS, FAVORITE) {
                filter = filter.copy(favoritesOnly = true)
                true
            }
        }

        private fun sorts() {
            SORTS.any { (pattern, order) ->
                take(Kind.SORT, pattern) {
                    sort = order
                    true
                }
            }
        }

        private fun types() {
            TYPES.forEach { (pattern, category) ->
                take(Kind.TYPE, pattern) {
                    filter = filter.copy(categories = filter.categories + category)
                    true
                }
            }
            FORMATS.forEach { (pattern, extensions) ->
                take(Kind.TYPE, pattern) {
                    filter = filter.copy(extensions = filter.extensions + extensions)
                    true
                }
            }
            // "dokumen pdf" means the PDFs, not every document as well.
            if (filter.extensions.isNotEmpty()) filter = filter.copy(categories = emptyList())
        }
    }

    private companion object {
        const val LARGE_BYTES = 100L shl 20
        const val MAX_BACK = 5_000L

        val QUOTED = Regex("\"([^\"]+)\"")
        val WORD_BREAK = Regex("[\\s,;]+")
        val EDGE = charArrayOf('.', '?', '!', ':', '(', ')')

        fun word(pattern: String) =
            Regex("(?<![\\p{L}\\p{N}])(?:$pattern)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

        val TAG = Regex("(?<![\\p{L}\\p{N}])(?:#([\\p{L}\\p{N}_-]+)|tag:\\s*([\\p{L}\\p{N}_-]+))", RegexOption.IGNORE_CASE)

        const val AMOUNT = "(\\d+(?:[.,]\\d+)?)\\s*(kb|mb|gb|tb|k|m|g)"
        val SIZE_ABOVE = Regex(
            "(?:(?:lebih (?:besar )?dari|di ?atas|minimal|larger than|bigger than|more than|over|above|at least)\\s+|>=?\\s*)$AMOUNT(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        val SIZE_BELOW = Regex(
            "(?:(?:kurang dari|lebih kecil dari|di ?bawah|maksimal|smaller than|less than|under|below|at most)\\s+|<=?\\s*)$AMOUNT(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        val SIZE_LARGE = word("file besar|berkas besar|ukuran besar|large files?|big files?")

        const val UNITS = "hari|minggu|bulan|tahun|days?|weeks?|months?|years?"
        val SPAN = word("(\\d{1,4})\\s*($UNITS)\\s+terakhir|(?:last|past)\\s+(\\d{1,4})\\s*($UNITS)")
        val AGO = word("(\\d{1,4})\\s*($UNITS)\\s+(?:yang lalu|lalu|ago)")

        val MONTHS = listOf(
            "januari|january|jan", "februari|february|feb", "maret|march|mar", "april|apr", "mei|may",
            "juni|june|jun", "juli|july|jul", "agustus|august|agu|aug", "september|sep|sept",
            "oktober|october|okt|oct", "november|nov", "desember|december|des|dec"
        ).map { it.split('|') }

        /** Alone, short forms and "may" or "march" are ordinary words, so those need a year. */
        const val YEAR_PATTERN = "((?:19|20)\\d{2})"
        val ALL_MONTHS = MONTHS.flatten().sortedByDescending { it.length }.joinToString("|")
        val BOUND = word("(sebelum|before|sejak|setelah|sesudah|mulai|after|since)\\s+(?:tahun\\s+)?(?:($ALL_MONTHS)\\s+)?$YEAR_PATTERN")
        val FULL_DATE = word("(\\d{1,2})\\s+($ALL_MONTHS)\\s+$YEAR_PATTERN")
        val MONTH_YEAR = word(
            "(?:bulan\\s+|month of\\s+)?($ALL_MONTHS)\\s+$YEAR_PATTERN|(?:bulan|di|in)\\s+(${MONTHS.map { it.first() }.joinToString("|")})"
        )
        val YEAR = word("(?:tahun\\s+|year\\s+|in\\s+|di\\s+)?$YEAR_PATTERN")
        val BEFORE_WORDS = setOf("sebelum", "before")

        fun month(name: String): Int? =
            MONTHS.indexOfFirst { name.lowercase() in it }.takeIf { it >= 0 }?.plus(1)

        fun unitOf(unit: String): Char = when (unit.lowercase().take(3)) {
            "har", "day" -> 'd'
            "min", "wee" -> 'w'
            "bul", "mon" -> 'm'
            else -> 'y'
        }

        fun monday(date: LocalDate): LocalDate =
            date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val NAMED_SPANS: List<Pair<Regex, (LocalDate) -> Pair<LocalDate, LocalDate>>> = listOf(
            word("hari ini|today") to { d -> d to d.plusDays(1) },
            word("kemarin|yesterday") to { d -> d.minusDays(1) to d },
            word("minggu ini|this week") to { d -> monday(d) to monday(d).plusWeeks(1) },
            word("minggu lalu|minggu kemarin|last week") to { d -> monday(d).minusWeeks(1) to monday(d) },
            word("bulan ini|this month") to { d -> d.withDayOfMonth(1) to d.withDayOfMonth(1).plusMonths(1) },
            word("bulan lalu|bulan kemarin|last month") to { d -> d.withDayOfMonth(1).minusMonths(1) to d.withDayOfMonth(1) },
            word("tahun ini|this year") to { d -> d.withDayOfYear(1) to d.withDayOfYear(1).plusYears(1) },
            word("tahun lalu|tahun kemarin|last year") to { d -> d.withDayOfYear(1).minusYears(1) to d.withDayOfYear(1) }
        )

        val NOT_BACKED_UP = word("belum (?:di)?(?:cadangkan|backup|back up|tercadang)|not backed up")
        val FAVORITE = word("favorit|favorites?|favourites?|berbintang|starred")

        val SORTS = listOf(
            word("terbesar|largest|biggest") to (FileSortField.SIZE to SortDirection.DESCENDING),
            word("terkecil|smallest") to (FileSortField.SIZE to SortDirection.ASCENDING),
            word("terbaru|newest|latest") to (FileSortField.DATE_TAKEN to SortDirection.DESCENDING),
            word("terlama|tertua|oldest") to (FileSortField.DATE_TAKEN to SortDirection.ASCENDING)
        )

        val TYPES = listOf(
            word("foto-foto|foto|gambar|photos?|pictures?|images?") to FileCategory.IMAGE,
            word("video|videos|film") to FileCategory.VIDEO,
            word("lagu|musik|audio|songs?|music") to FileCategory.AUDIO,
            word("dokumen|documents?") to FileCategory.DOCUMENT,
            word("buku|e-?books?|books?") to FileCategory.BOOK,
            word("arsip|archives?") to FileCategory.ARCHIVE,
            word("aplikasi|apps?") to FileCategory.APP
        )

        val FORMATS = listOf(
            word("pdf") to listOf("pdf"),
            word("word|docx?") to listOf("doc", "docx"),
            word("excel|spreadsheets?|xlsx?") to listOf("xls", "xlsx", "csv"),
            word("powerpoint|slides?|pptx?") to listOf("ppt", "pptx"),
            word("zip|rar") to listOf("zip", "rar", "7z"),
            word("apk") to listOf("apk"),
            word("mp3") to listOf("mp3"),
            word("mp4") to listOf("mp4"),
            word("png") to listOf("png"),
            word("jpe?g") to listOf("jpg", "jpeg"),
            word("catatan|notes?") to listOf("md", "txt")
        )

        val FILLER = setOf(
            "yang", "file", "files", "berkas", "cari", "carikan", "temukan", "tampilkan", "semua", "dari",
            "di", "pada", "dengan", "ukuran", "dan", "ke", "milik", "saya", "aku", "folder", "isi",
            "the", "my", "me", "find", "show", "search", "all", "from", "in", "on", "with", "of", "a",
            "an", "and", "taken", "diambil", "dibuat", "berisi", "tentang", "about", "containing"
        )
    }
}
