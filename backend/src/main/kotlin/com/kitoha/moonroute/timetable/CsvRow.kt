package com.kitoha.moonroute.timetable

object CsvRow {
    fun parse(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val character = line[index]
            when {
                character == '"' && quoted && line.getOrNull(index + 1) == '"' -> {
                    current.append('"')
                    index++
                }

                character == '"' -> quoted = !quoted

                character == ',' && !quoted -> {
                    cells += current.toString()
                    current.clear()
                }

                else -> current.append(character)
            }
            index++
        }
        cells += current.toString()
        return cells.map { it.removePrefix("\uFEFF").trim() }
    }
}
