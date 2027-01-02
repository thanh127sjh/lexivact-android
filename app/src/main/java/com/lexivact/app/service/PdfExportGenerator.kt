package com.lexivact.app.service

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.lexivact.app.domain.io.PrintableStudyEntry
import java.io.OutputStream

/**
 * Generates clean, printable A4 Vietnamese Unicode PDFs using Android's built-in
 * [PdfDocument] API (zero external dependencies, 100% offline).
 */
object PdfExportGenerator {

    private const val PAGE_WIDTH_PT = 595
    private const val PAGE_HEIGHT_PT = 842
    private const val MARGIN_X = 36f
    private const val MARGIN_TOP = 42f
    private const val MARGIN_BOTTOM = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH_PT - MARGIN_X * 2

    fun writeStudySheetPdf(
        title: String,
        subtitle: String,
        entries: List<PrintableStudyEntry>,
        outputStream: OutputStream
    ) {
        val document = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 45, 78)
                textSize = 15f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(90, 102, 118)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 28, 38)
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(179, 84, 18)
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(45, 52, 62)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(214, 220, 228)
                strokeWidth = 0.8f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(120, 130, 145)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            var pageNumber = 1
            var page = startNewPage(document, pageNumber)
            var canvas = page.canvas
            var y = MARGIN_TOP

            // Document header on page 1
            for (line in wrapText(title, titlePaint, CONTENT_WIDTH)) {
                canvas.drawText(line, MARGIN_X, y, titlePaint)
                y += 19f
            }
            for (line in wrapText(subtitle, subtitlePaint, CONTENT_WIDTH)) {
                canvas.drawText(line, MARGIN_X, y, subtitlePaint)
                y += 13f
            }
            y += 4f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH_PT - MARGIN_X, y, dividerPaint)
            y += 14f

            if (entries.isEmpty()) {
                canvas.drawText("Hiện chưa có mục nào cần xuất trong danh sách này.", MARGIN_X, y, bodyPaint)
            } else {
                for (entry in entries) {
                    val headingLines = wrapText(entry.heading, headingPaint, CONTENT_WIDTH)
                    val badgeLines = if (entry.badge.isNotBlank()) {
                        wrapText(entry.badge, badgePaint, CONTENT_WIDTH)
                    } else {
                        emptyList()
                    }
                    val wrappedBody = entry.bodyLines.flatMap { line ->
                        wrapText(line, bodyPaint, CONTENT_WIDTH - 8f)
                    }
                    val estimatedHeight =
                        headingLines.size * 14f +
                            badgeLines.size * 12f +
                            wrappedBody.size * 13f +
                            16f

                    if (y + estimatedHeight > PAGE_HEIGHT_PT - MARGIN_BOTTOM - 16f && y > MARGIN_TOP + 40f) {
                        drawFooter(canvas, pageNumber, footerPaint)
                        document.finishPage(page)
                        pageNumber++
                        page = startNewPage(document, pageNumber)
                        canvas = page.canvas
                        y = MARGIN_TOP
                    }

                    for (line in headingLines) {
                        canvas.drawText(line, MARGIN_X, y, headingPaint)
                        y += 14f
                    }
                    for (line in badgeLines) {
                        canvas.drawText(line, MARGIN_X, y, badgePaint)
                        y += 12f
                    }
                    for (line in wrappedBody) {
                        if (y > PAGE_HEIGHT_PT - MARGIN_BOTTOM - 16f) {
                            drawFooter(canvas, pageNumber, footerPaint)
                            document.finishPage(page)
                            pageNumber++
                            page = startNewPage(document, pageNumber)
                            canvas = page.canvas
                            y = MARGIN_TOP
                        }
                        canvas.drawText(line, MARGIN_X + 6f, y, bodyPaint)
                        y += 13f
                    }
                    y += 4f
                    canvas.drawLine(MARGIN_X, y, PAGE_WIDTH_PT - MARGIN_X, y, dividerPaint)
                    y += 11f
                }
            }

            drawFooter(canvas, pageNumber, footerPaint)
            document.finishPage(page)
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    private fun startNewPage(document: PdfDocument, pageNumber: Int): PdfDocument.Page {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create()
        return document.startPage(pageInfo)
    }

    private fun drawFooter(canvas: android.graphics.Canvas, pageNumber: Int, paint: Paint) {
        val footerText = "LexiVACT • Trang $pageNumber"
        canvas.drawText(footerText, MARGIN_X, PAGE_HEIGHT_PT - 18f, paint)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val cleaned = text.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        for (rawParagraph in cleaned.split('\n')) {
            val words = rawParagraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            val line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line.clear()
                    line.append(candidate)
                } else {
                    if (line.isNotEmpty()) {
                        result += line.toString()
                        line.clear()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        line.append(word)
                    } else {
                        // Break unusually long token so it never overflows the page margin.
                        var chunk = StringBuilder()
                        for (ch in word) {
                            if (paint.measureText(chunk.toString() + ch) > maxWidth && chunk.isNotEmpty()) {
                                result += chunk.toString()
                                chunk = StringBuilder()
                            }
                            chunk.append(ch)
                        }
                        if (chunk.isNotEmpty()) {
                            line.append(chunk)
                        }
                    }
                }
            }
            if (line.isNotEmpty()) {
                result += line.toString()
            }
        }
        return result
    }
}
