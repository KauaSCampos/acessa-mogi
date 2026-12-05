package com.acessamogi.app.model

data class CommunityReview(
    val id: String, val userName: String, val userInitials: String,
    val disability: AccessibilityNeed?, val date: String, val score: Int,
    val establishmentId: String, val comment: String,
)
