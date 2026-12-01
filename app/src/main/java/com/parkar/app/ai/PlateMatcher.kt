package com.parkar.app.ai

/**
 * Decides whether OCR text matches the saved plate, comparing **digits only**.
 *
 * Example: saved plate "12345 | ب | 6" -> digits "123456".
 * OCR on the car might give "12345 l 6", "123456", "12845 6" (one misread digit) or even
 * "WW 12345 6 MA" -> all of these match. We allow one wrong digit, or one missing digit.
 */
object PlateMatcher {

    /** Fewer saved digits than this and matching is too risky (too many false positives). */
    private const val MIN_DIGITS = 4

    fun digits(text: String): String = text.filter { it in '0'..'9' }

    fun matches(savedPlate: String?, ocrText: String): Boolean {
        val saved = digits(savedPlate ?: return false)
        val read = digits(ocrText)
        if (saved.length < MIN_DIGITS || read.isEmpty()) return false

        // 1. Same length or longer: slide over the OCR digits, allow one substitution.
        if (read.length >= saved.length) {
            for (start in 0..read.length - saved.length) {
                val window = read.substring(start, start + saved.length)
                if (hammingDistance(window, saved) <= 1) return true
            }
        }
        // 2. One digit missed by the OCR: removing one saved digit gives the OCR text.
        if (read.length == saved.length - 1) {
            for (skip in saved.indices) {
                if (saved.removeRange(skip, skip + 1) == read) return true
            }
        }
        return false
    }

    private fun hammingDistance(a: String, b: String): Int = a.indices.count { a[it] != b[it] }
}
