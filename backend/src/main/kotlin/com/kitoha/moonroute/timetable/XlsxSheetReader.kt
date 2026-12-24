package com.kitoha.moonroute.timetable

import java.nio.file.Path
import java.util.zip.ZipFile
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader

class XlsxSheetReader(private val file: Path) {
    private val xmlFactory =
        XMLInputFactory.newFactory().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
            setProperty(XMLInputFactory.IS_COALESCING, true)
        }

    fun forEachRow(onRow: (List<String>) -> Unit) {
        ZipFile(file.toFile()).use { zip ->
            val sharedStrings = zip.readXml("xl/sharedStrings.xml", ::readSharedStrings).orEmpty()
            val sheet =
                zip
                    .entries()
                    .asSequence()
                    .map { it.name }
                    .filter { it.startsWith("xl/worksheets/sheet") }
                    .minOrNull()
            requireNotNull(sheet) { "시트를 찾을 수 없습니다: ${file.fileName}" }
            zip.readXml(sheet) { readRows(it, sharedStrings, onRow) }
        }
    }

    private fun <T> ZipFile.readXml(entryName: String, read: (XMLStreamReader) -> T): T? {
        val entry = getEntry(entryName) ?: return null
        return getInputStream(entry).buffered().use { read(xmlFactory.createXMLStreamReader(it)) }
    }

    private fun readSharedStrings(xml: XMLStreamReader): List<String> {
        val strings = mutableListOf<String>()
        val current = StringBuilder()
        var insidePhonetic = false
        while (xml.hasNext()) {
            when (xml.next()) {
                XMLStreamConstants.START_ELEMENT ->
                    when (xml.localName) {
                        "si" -> current.clear()
                        "rPh" -> insidePhonetic = true
                        "t" -> if (!insidePhonetic) current.append(xml.elementText)
                    }

                XMLStreamConstants.END_ELEMENT ->
                    when (xml.localName) {
                        "si" -> strings += current.toString()
                        "rPh" -> insidePhonetic = false
                    }
            }
        }
        return strings
    }

    private fun readRows(xml: XMLStreamReader, sharedStrings: List<String>, onRow: (List<String>) -> Unit) {
        var cells = mutableListOf<String>()
        var column = 0
        var type: String? = null
        while (xml.hasNext()) {
            when (xml.next()) {
                XMLStreamConstants.START_ELEMENT ->
                    when (xml.localName) {
                        "row" -> cells = mutableListOf()

                        "c" -> {
                            column = columnIndex(xml.getAttributeValue(null, "r"), cells.size)
                            type = xml.getAttributeValue(null, "t")
                            while (cells.size <= column) cells += ""
                        }

                        "v" -> {
                            val text = xml.elementText
                            cells[column] = if (type == "s") sharedStrings[text.toInt()] else text
                        }

                        "t" -> cells[column] += xml.elementText
                    }

                XMLStreamConstants.END_ELEMENT -> if (xml.localName == "row") onRow(cells)
            }
        }
    }

    private fun columnIndex(reference: String?, fallback: Int): Int {
        if (reference == null) return fallback
        return reference.takeWhile { it.isLetter() }.fold(0) { index, letter -> index * 26 + (letter - 'A' + 1) } - 1
    }
}
