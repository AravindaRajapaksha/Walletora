package com.example.myapplication.walletora.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Exact monetary parsing, validation, and formatting using 64-bit integer minor units.
 *
 * Example: LKR 1,250.50 == 125050L minor units (scale = 2).
 * Never uses Float or Double for authoritative financial arithmetic.
 */
object Money {
    const val DEFAULT_CURRENCY = "LKR"
    const val MINOR_UNITS_PER_MAJOR = 100L
    const val MAX_SAFE_MINOR_UNITS = 999_999_999_999_99L // ~999 billion LKR, prevents Long overflow

    sealed class ParseResult {
        data class Success(val minorUnits: Long) : ParseResult()
        data class Error(val message: String) : ParseResult()
    }

    /**
     * Parses a user-entered decimal string (e.g., "1,250.50", "5000", "45.5") into exact minor units.
     * Rejects non-numeric strings, more than 2 decimal places (unless [roundExtraDecimals] is true),
     * negative numbers (unless [allowNegative] is true), and overflow values.
     */
    fun parseToMinorUnits(
        rawInput: String,
        allowZero: Boolean = false,
        allowNegative: Boolean = false,
        roundExtraDecimals: Boolean = false,
    ): ParseResult {
        val cleaned = rawInput.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) {
            return ParseResult.Error("Enter an amount")
        }
        val decimal = try {
            BigDecimal(cleaned)
        } catch (_: NumberFormatException) {
            return ParseResult.Error("Enter a valid numeric amount")
        }

        if (!allowNegative && decimal < BigDecimal.ZERO) {
            return ParseResult.Error("Amount cannot be negative")
        }
        if (!allowZero && decimal.compareTo(BigDecimal.ZERO) == 0) {
            return ParseResult.Error("Amount must be greater than zero")
        }

        val normalized = decimal.stripTrailingZeros()
        val effectiveScale = normalized.scale().coerceAtLeast(0)
        val scaled = if (effectiveScale > 2) {
            if (!roundExtraDecimals) {
                return ParseResult.Error("Use at most 2 decimal places")
            }
            decimal.setScale(2, RoundingMode.HALF_UP)
        } else {
            decimal.setScale(2, RoundingMode.UNNECESSARY)
        }

        val minorBig = scaled.movePointRight(2)
        val minorLong = try {
            minorBig.longValueExact()
        } catch (_: ArithmeticException) {
            return ParseResult.Error("Amount is too large")
        }

        if (abs(minorLong) > MAX_SAFE_MINOR_UNITS) {
            return ParseResult.Error("Amount exceeds supported limit")
        }

        return ParseResult.Success(minorLong)
    }

    fun safeAdd(a: Long, b: Long): Long {
        return try {
            Math.addExact(a, b)
        } catch (_: ArithmeticException) {
            throw IllegalStateException("Monetary addition overflow")
        }
    }

    fun safeSubtract(a: Long, b: Long): Long {
        return try {
            Math.subtractExact(a, b)
        } catch (_: ArithmeticException) {
            throw IllegalStateException("Monetary subtraction overflow")
        }
    }

    fun format(
        minorUnits: Long,
        currency: String = DEFAULT_CURRENCY,
        showSign: Boolean = false,
        hideAmount: Boolean = false,
        showDecimalsWhenWhole: Boolean = true,
    ): String {
        if (hideAmount) {
            return "$currency ••••••"
        }
        val isNegative = minorUnits < 0L
        val absMinor = if (minorUnits == Long.MIN_VALUE) MAX_SAFE_MINOR_UNITS else abs(minorUnits)
        val major = absMinor / MINOR_UNITS_PER_MAJOR
        val cents = absMinor % MINOR_UNITS_PER_MAJOR

        val symbols = DecimalFormatSymbols(Locale.US)
        val majorFormatted = DecimalFormat("#,##0", symbols).format(major)
        val amountText = if (showDecimalsWhenWhole || cents != 0L) {
            "$majorFormatted.${cents.toString().padStart(2, '0')}"
        } else {
            majorFormatted
        }

        val prefix = when {
            isNegative -> "-"
            showSign && minorUnits > 0L -> "+"
            else -> ""
        }
        return "$prefix$currency $amountText"
    }

    fun formatInputValue(minorUnits: Long): String {
        val isNegative = minorUnits < 0L
        val absMinor = abs(minorUnits)
        val major = absMinor / MINOR_UNITS_PER_MAJOR
        val cents = absMinor % MINOR_UNITS_PER_MAJOR
        val sign = if (isNegative) "-" else ""
        return if (cents == 0L) {
            "$sign$major"
        } else {
            "$sign$major.${cents.toString().padStart(2, '0')}"
        }
    }

    fun formatCompact(
        minorUnits: Long,
        currency: String = DEFAULT_CURRENCY,
        hideAmount: Boolean = false,
    ): String {
        if (hideAmount) return "$currency ••••"
        val isNegative = minorUnits < 0L
        val absMajor = abs(minorUnits) / MINOR_UNITS_PER_MAJOR.toDouble()
        val sign = if (isNegative) "-" else ""
        return when {
            absMajor >= 1_000_000.0 -> "$sign$currency ${String.format(Locale.US, "%.2fM", absMajor / 1_000_000.0)}"
            absMajor >= 10_000.0 -> "$sign$currency ${String.format(Locale.US, "%.1fK", absMajor / 1_000.0)}"
            else -> format(minorUnits, currency, showDecimalsWhenWhole = false)
        }
    }
}
