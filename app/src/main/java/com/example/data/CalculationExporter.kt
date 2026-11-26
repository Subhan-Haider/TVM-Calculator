package apps.subhanh.com.data

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline CSV & standards-compliant PDF 1.4 exporter.
 * Uses Storage Access Framework (CreateDocument URI) so zero storage permissions are needed.
 * Must NEVER be invoked while Exam Mode is active.
 */
object CalculationExporter {

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun buildCsvContent(records: List<CalculationRecordEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("ID,Timestamp,Title,Mode,Solved,N,I/Y,PV,PMT,FV,P/Y,C/Y,Timing,Summary")
        for (r in records) {
            val ts = dateFormatter.format(Date(r.updatedAt))
            sb.appendLine(
                listOf(
                    r.id.toString(),
                    escapeCsv(ts),
                    escapeCsv(r.title),
                    escapeCsv(r.mode),
                    escapeCsv(r.solvedVariable),
                    r.n.toString(),
                    r.iy.toString(),
                    r.pv.toString(),
                    r.pmt.toString(),
                    r.fv.toString(),
                    r.py.toString(),
                    r.cy.toString(),
                    escapeCsv(r.paymentTiming),
                    escapeCsv(r.summaryResult)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun writeCsvToUri(context: Context, uri: Uri, records: List<CalculationRecordEntity>): Result<Unit> =
        runCatching {
            val csv = buildCsvContent(records)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open output stream for selected file.")
        }

    fun writePdfToUri(context: Context, uri: Uri, records: List<CalculationRecordEntity>): Result<Unit> =
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writePdfStream(out, records)
            } ?: error("Unable to open output stream for PDF export.")
        }

    /**
     * Generates a clean, multi-page ISO PDF 1.4 document with valid xref table.
     * Pure Kotlin implementation ensures deterministic offline export across all Android versions and JVM tests.
     */
    fun writePdfStream(output: OutputStream, records: List<CalculationRecordEntity>) {
        val linesPerPage = 44
        val allLines = mutableListOf<String>()
        allLines.add("TVM CALCULATOR - CALCULATION HISTORY EXPORT")
        allLines.add("Generated Offline: ${dateFormatter.format(Date())}   |   Records: ${records.size}")
        allLines.add("------------------------------------------------------------------------------")

        if (records.isEmpty()) {
            allLines.add("No saved calculations found.")
        } else {
            records.forEachIndexed { idx, record ->
                val ts = dateFormatter.format(Date(record.updatedAt))
                allLines.add("${idx + 1}. ${record.title} [${record.mode}] ($ts)")
                allLines.add("   Result: ${record.summaryResult}")
                if (record.mode == "BASIC") {
                    allLines.add("   N=${record.n}  I/Y=${record.iy}%  PV=${record.pv}  PMT=${record.pmt}  FV=${record.fv}")
                    allLines.add("   P/Y=${record.py}  C/Y=${record.cy}  Mode=${record.paymentTiming}  Solved=${record.solvedVariable}")
                } else {
                    allLines.add("   ${record.detailsText.replace('\n', ' ').take(78)}")
                }
                allLines.add("")
            }
        }

        val pages = allLines.chunked(linesPerPage).ifEmpty { listOf(listOf("TVM Calculator Export")) }
        val objects = mutableListOf<String>()

        // Object 1: Catalog, Object 2: Pages, Object 3: Font (Courier for aligned financial columns)
        val pageCount = pages.size
        val firstPageObjNum = 4
        val kidsRefs = (0 until pageCount).joinToString(" ") { "${firstPageObjNum + it * 2} 0 R" }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [ $kidsRefs ] /Count $pageCount >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>")

        pages.forEachIndexed { pIdx, pageLines ->
            val pageObjNum = firstPageObjNum + pIdx * 2
            val contentObjNum = pageObjNum + 1
            val streamContent = buildString {
                append("BT\n/F1 9 Tf\n42 790 Td\n15 TL\n")
                pageLines.forEachIndexed { lineIdx, line ->
                    val safe = escapePdfText(line.take(86))
                    if (lineIdx == 0) append("($safe) Tj\n") else append("T* ($safe) Tj\n")
                }
                append("ET\n")
            }
            val streamBytes = streamContent.toByteArray(Charsets.US_ASCII)
            objects.add(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                    "/Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjNum 0 R >>"
            )
            objects.add("<< /Length ${streamBytes.size} >>\nstream\n$streamContent\nendstream")
        }

        val buffer = ByteArrayOutputStream()
        fun writeAscii(s: String) = buffer.write(s.toByteArray(Charsets.US_ASCII))

        writeAscii("%PDF-1.4\n")
        val offsets = IntArray(objects.size + 1)
        objects.forEachIndexed { idx, body ->
            val objNum = idx + 1
            offsets[objNum] = buffer.size()
            writeAscii("$objNum 0 obj\n$body\nendobj\n")
        }

        val xrefOffset = buffer.size()
        writeAscii("xref\n0 ${objects.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1..objects.size) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n" +
                "startxref\n$xrefOffset\n%%EOF\n"
        )

        output.write(buffer.toByteArray())
        output.flush()
    }

    private fun escapePdfText(raw: String): String = buildString {
        for (ch in raw) {
            when {
                ch == '\\' -> append("\\\\")
                ch == '(' -> append("\\(")
                ch == ')' -> append("\\)")
                ch.code in 32..126 -> append(ch)
                else -> append(' ')
            }
        }
    }

    private fun escapeCsv(raw: String): String {
        val sanitized = if (raw.isNotEmpty() && raw[0] in listOf('=', '+', '-', '@')) "'$raw" else raw
        return "\"${sanitized.replace("\"", "\"\"")}\""
    }
}
