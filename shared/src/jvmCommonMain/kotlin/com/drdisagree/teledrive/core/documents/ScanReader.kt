package com.drdisagree.teledrive.core.documents

import com.drdisagree.teledrive.domain.model.ScanInsight
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapNotNull

/** Guesses a good name and a due date from the words on a scan, without any service. */
class ScanReader(private val zone: () -> ZoneId = ZoneId::systemDefault) {

    private enum class Kind(val title: String, val words: List<String>) {
        PASSPORT("Paspor", listOf("passport", "paspor")),
        ID_CARD("KTP", listOf("kartu tanda penduduk", "provinsi", "nik")),
        LICENCE("SIM", listOf("surat izin mengemudi", "driving licen")),
        VEHICLE("STNK", listOf("surat tanda nomor kendaraan", "stnk")),
        WARRANTY("Garansi", listOf("garansi", "warranty")),
        INVOICE("Tagihan", listOf("invoice", "faktur", "tagihan", "jatuh tempo", "amount due")),
        RECEIPT("Struk", listOf("struk", "receipt", "kasir", "cashier", "tunai", "kembali", "subtotal", "total")),
        LETTER("Surat", listOf("dengan hormat", "perihal", "dear "))
    }

    /** Null when there are too few words to say anything. */
    fun read(text: String): ScanInsight? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.sumOf { it.length } < MIN_LETTERS) return null
        val lower = text.lowercase()
        val kind = Kind.entries.firstOrNull { kind ->
            kind.words.any { word -> Regex("(?<![a-z])" + Regex.escape(word)).containsMatchIn(lower) }
        }
        val due = lines.indices.firstOrNull { index -> DUE.containsMatchIn(lines[index]) }?.let { index ->
            dates(lines[index].substring(DUE.find(lines[index])!!.range.last + 1)).firstOrNull()
                ?: lines.getOrNull(index + 1)?.let { dates(it).firstOrNull() }
        }
        val day = lines.flatMap(::dates).firstOrNull { it != due && !it.isAfter(LocalDate.now(zone()).plusDays(1)) }
        val from = lines.take(HEAD_LINES).firstOrNull(::isTitle)
        val total = total(lines).takeIf { kind == Kind.RECEIPT || kind == Kind.INVOICE }
        val name = listOfNotNull(kind?.title, from?.let(::tidy)?.takeIf { !it.equals(kind?.title, true) }, day?.toString(), total)
            .joinToString(" ").ifEmpty { return null }
        return ScanInsight(
            name = name.take(MAX_NAME).trim(),
            dueAt = due?.atStartOfDay(zone())?.toInstant()?.toEpochMilli(),
            tag = kind?.title
        )
    }

    /** A heading has letters, no long numbers and is no address. */
    private fun isTitle(line: String): Boolean =
        line.count { it.isLetter() } >= 3 && line.count { it.isDigit() } <= 2 && line.length <= MAX_TITLE &&
                !Regex("^(jl|jalan|telp|tel|npwp|alamat|no)[. :]", RegexOption.IGNORE_CASE).containsMatchIn(line)

    private fun tidy(line: String): String = line.replace(Regex("[^\\p{L}\\p{N} &.-]"), " ").replace(Regex("\\s+"), " ").trim()
        .let { if (it.any { letter -> letter.isLowerCase() }) it else it.lowercase().split(' ').joinToString(" ") { word -> word.replaceFirstChar(Char::uppercase) } }

    /** The largest amount on a line that names the total, since change and tax are smaller. */
    private fun total(lines: List<String>): String? {
        val near = lines.indices.filter { TOTAL.containsMatchIn(lines[it]) && !Regex("sub ?total", RegexOption.IGNORE_CASE).containsMatchIn(lines[it]) }
            .flatMap { listOfNotNull(lines[it], lines.getOrNull(it + 1)?.takeIf { next -> next.none(Char::isLetter) || next.startsWith("Rp", true) }) }
        val amount = near.flatMap { AMOUNT.findAll(it).map { found -> found.value } }
            .mapNotNull { it.replace(Regex("[.,]\\d{2}$"), "").filter(Char::isDigit).toLongOrNull() }
            .filter { it in 100..999_999_999_999 }.maxOrNull() ?: return null
        return "Rp" + amount.toString().reversed().chunked(3).joinToString(".").reversed()
    }

    private fun dates(line: String): List<LocalDate> {
        val found = mutableListOf<LocalDate?>()
        ISO.findAll(line).forEach { found += date(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
        NUMBERS.findAll(line).forEach { found += date(it.groupValues[3], it.groupValues[2], it.groupValues[1]) }
        NAMED.findAll(line).forEach { match ->
            val month = MONTHS.indexOfFirst { names -> names.any { match.groupValues[2].lowercase().startsWith(it) } } + 1
            if (month > 0) found += date(match.groupValues[3], month.toString(), match.groupValues[1])
        }
        return found.filterNotNull()
    }

    private fun date(year: String, month: String, day: String): LocalDate? = runCatching {
        val full = year.toInt().let { if (it < 100) 2000 + it else it }
        LocalDate.of(full, month.toInt(), day.toInt())
    }.getOrNull()?.takeIf { it.year in 1990..2100 }

    private companion object {
        const val MIN_LETTERS = 12
        const val HEAD_LINES = 6
        const val MAX_TITLE = 40
        const val MAX_NAME = 80
        val DUE = Regex(
            "jatuh tempo|berlaku (?:hingga|sampai|s/d)|masa berlaku|tanggal habis berlaku|due date|payment due|valid until|expir\\w*(?: date)?|date of expiry",
            RegexOption.IGNORE_CASE
        )
        val TOTAL = Regex("total|jumlah|amount", RegexOption.IGNORE_CASE)
        val AMOUNT = Regex("\\d{1,3}(?:[.,]\\d{3})+(?:[.,]\\d{2})?|\\d{3,}")
        val ISO = Regex("(?<!\\d)(\\d{4})-(\\d{1,2})-(\\d{1,2})(?!\\d)")
        val NUMBERS = Regex("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})(?!\\d)")
        val NAMED = Regex("(?<!\\d)(\\d{1,2})[ -]([A-Za-z]{3,9})[ -](\\d{4})(?!\\d)")
        val MONTHS = listOf(
            listOf("jan"), listOf("feb"), listOf("mar"), listOf("apr"), listOf("mei", "may"), listOf("jun"),
            listOf("jul"), listOf("agu", "ags", "aug"), listOf("sep"), listOf("okt", "oct"), listOf("nov"), listOf("des", "dec")
        )
    }
}
