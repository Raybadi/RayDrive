package com.drdisagree.teledrive.core.files


/** The tasks in a Markdown note. Every other line of the note stays exactly as it is. */
object Checklist {

    data class Line(val text: String, val isTask: Boolean, val done: Boolean = false, val indent: String = "")

    private val TASK = Regex("""^(\s*)[-*+] \[([ xX])] ?(.*)$""")

    fun isIn(body: String): Boolean = body.lineSequence().any(TASK::matches)

    fun read(body: String): List<Line> = body.split('\n').map { line ->
        TASK.matchEntire(line)?.let { Line(it.groupValues[3], true, it.groupValues[2] != " ", it.groupValues[1]) }
            ?: Line(line, isTask = false)
    }

    fun write(lines: List<Line>): String = lines.joinToString("\n") { line ->
        if (line.isTask) "${line.indent}- [${if (line.done) "x" else " "}] ${line.text}" else line.text
    }

    /** Behind the last task, so a closing remark stays at the end. */
    fun add(body: String, tasks: List<String>): String {
        val lines = read(body).toMutableList()
        val fresh = tasks.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.map { Line(it, isTask = true) }
        val last = lines.indexOfLast { it.isTask }
        when {
            last >= 0 -> lines.addAll(last + 1, fresh)
            body.isBlank() -> return write(fresh)
            else -> lines += listOf(Line("", isTask = false)) + fresh
        }
        return write(lines)
    }

    /** Marks the tasks that match one of [names], ignoring case; returns the note and how many it found. */
    fun mark(body: String, names: List<String>, done: Boolean): Pair<String, Int> {
        val wanted = names.map { it.trim().lowercase() }.toSet()
        var found = 0
        val lines = read(body).map { line ->
            if (line.isTask && line.text.trim().lowercase() in wanted) line.copy(done = done).also { found++ } else line
        }
        return write(lines) to found
    }

    fun withoutDone(body: String): String = write(read(body).filterNot { it.isTask && it.done })
}
