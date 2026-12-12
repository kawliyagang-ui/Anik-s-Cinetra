package com.cinetra.shared.util

import java.time.LocalDate
import java.util.Random

/**
 * Deterministic daily shuffle utility keyed on calendar date (yyyy-MM-dd) + section salt.
 * Produces a stable order within the same day and a new order on each subsequent calendar day.
 */
object DailyRotation {

    private const val FNV_OFFSET_BASIS = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV_PRIME = 1099511628211L

    fun seedForDate(
        date: LocalDate = LocalDate.now(),
        salt: String = "",
    ): Long {
        val dateString = date.toString() // yyyy-MM-dd
        val key = if (salt.isBlank()) dateString else "${dateString}_$salt"
        var hash = FNV_OFFSET_BASIS
        for (ch in key) {
            hash = hash xor ch.code.toLong()
            hash *= FNV_PRIME
        }
        return hash
    }

    fun <T> shuffleForDate(
        items: List<T>,
        date: LocalDate = LocalDate.now(),
        salt: String = "",
    ): List<T> {
        if (items.size <= 1) return items
        return items.shuffled(Random(seedForDate(date, salt)))
    }
}
