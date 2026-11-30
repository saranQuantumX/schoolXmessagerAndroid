package com.schoolx.schoolxmessenger.core.theme

import android.graphics.Color

object AppTheme {
    val primary get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB")
    val primaryDark get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1D4ED8")
    val primaryLight get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#EFF6FF")
    val gradientStart get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#0B194C")
    val gradientEnd get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB")
    val screenBackground = Color.parseColor("#F8FAFC")
    val cardBackground = Color.parseColor("#FFFFFF")
    val cardBorder = Color.parseColor("#E2E8F0")
    val textPrimary = Color.parseColor("#0F172A")
    val textSecondary = Color.parseColor("#475569")
    val textMuted = Color.parseColor("#94A3B8")

    val presentGreen = Color.parseColor("#059669")
    val absentRed = Color.parseColor("#DC2626")
    val lateOrange = Color.parseColor("#D97706")
    val odPurple = Color.parseColor("#7E22CE")

    object Status {
        val successText = Color.parseColor("#059669")
        val successBg = Color.parseColor("#ECFDF5")
        val successBorder = Color.parseColor("#A7F3D0")

        val dangerText = Color.parseColor("#DC2626")
        val dangerBg = Color.parseColor("#FEF2F2")
        val dangerBorder = Color.parseColor("#FECACA")

        val warningText = Color.parseColor("#D97706")
        val warningBg = Color.parseColor("#FFFBEB")
        val warningBorder = Color.parseColor("#FDE68A")

        val purpleText = Color.parseColor("#7E22CE")
        val purpleBg = Color.parseColor("#F3E8FF")

        val infoText get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB")
        val infoBg get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#EFF6FF")
    }
}
