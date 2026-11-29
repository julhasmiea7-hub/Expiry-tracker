package com.example.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object ExpiryCalculator {
    private val displayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy")

    fun evaluate(expiryEpochDay: Long, today: LocalDate = LocalDate.now()): ExpiryStatusInfo {
        val expiryDate = LocalDate.ofEpochDay(expiryEpochDay)
        val daysRemaining = ChronoUnit.DAYS.between(today, expiryDate)

        // Products expiring today (daysRemaining == 0) are NOT treated as expired until next calendar day.
        return when {
            daysRemaining < 0 -> {
                val daysAgo = -daysRemaining
                ExpiryStatusInfo(
                    daysRemaining = daysRemaining,
                    tier = ExpiryTier.EXPIRED,
                    badgeText = if (daysAgo == 1L) "Expired 1 day ago" else "Expired $daysAgo days ago",
                    isExpired = true
                )
            }
            daysRemaining == 0L -> ExpiryStatusInfo(
                daysRemaining = 0L,
                tier = ExpiryTier.CRITICAL,
                badgeText = "Expires Today",
                isExpired = false
            )
            daysRemaining == 1L -> ExpiryStatusInfo(
                daysRemaining = 1L,
                tier = ExpiryTier.CRITICAL,
                badgeText = "Expires Tomorrow",
                isExpired = false
            )
            daysRemaining <= 3L -> ExpiryStatusInfo(
                daysRemaining = daysRemaining,
                tier = ExpiryTier.CRITICAL,
                badgeText = "$daysRemaining days left",
                isExpired = false
            )
            daysRemaining <= 7L -> ExpiryStatusInfo(
                daysRemaining = daysRemaining,
                tier = ExpiryTier.WARNING,
                badgeText = "$daysRemaining days left",
                isExpired = false
            )
            daysRemaining <= 15L -> ExpiryStatusInfo(
                daysRemaining = daysRemaining,
                tier = ExpiryTier.UPCOMING,
                badgeText = "$daysRemaining days left",
                isExpired = false
            )
            daysRemaining <= 30L -> ExpiryStatusInfo(
                daysRemaining = daysRemaining,
                tier = ExpiryTier.UPCOMING,
                badgeText = "$daysRemaining days left",
                isExpired = false
            )
            else -> ExpiryStatusInfo(
                daysRemaining = daysRemaining,
                tier = ExpiryTier.SAFE,
                badgeText = "$daysRemaining days left",
                isExpired = false
            )
        }
    }

    fun matchesFilter(status: ExpiryStatusInfo, filter: ExpiryFilter): Boolean {
        return when (filter) {
            ExpiryFilter.ALL -> true
            ExpiryFilter.EXPIRING_30 -> !status.isExpired && status.daysRemaining in 0L..30L
            ExpiryFilter.EXPIRING_15 -> !status.isExpired && status.daysRemaining in 0L..15L
            ExpiryFilter.EXPIRING_7 -> !status.isExpired && status.daysRemaining in 0L..7L
            ExpiryFilter.EXPIRING_TOMORROW -> status.daysRemaining == 1L
            ExpiryFilter.EXPIRING_TODAY -> status.daysRemaining == 0L
            ExpiryFilter.EXPIRED -> status.isExpired
        }
    }

    fun formatDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(displayFormatter)

    fun formatDate(date: LocalDate): String =
        date.format(displayFormatter)
}
