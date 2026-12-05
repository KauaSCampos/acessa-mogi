package com.acessamogi.app.model

data class PlaceCategory(val id: String, val label: String, val color: String, val background: String, val icon: String)
data class MapPosition(val x: Int, val y: Int) : java.io.Serializable

// Presentation labels from Figma; not demonstration records or a server filter contract.
object SearchPresentation {
    val accessibilityFilters = listOf(
        "ramp" to "Rampa de acesso", "elevator" to "Elevador",
        "accessibleParking" to "Estacionamento PCD", "libras" to "Atendimento em Libras",
        "braille" to "Informações em Braille", "accessibleBathroom" to "Banheiro adaptado",
        "tactileFloor" to "Piso tátil",
    )

    fun matchesFeatures(filters: Set<String>, features: Map<String, Boolean>) =
        filters.all { features[it] == true }
}
data class Establishment(
    val id: String, val name: String, val category: String, val categoryLabel: String,
    val address: String, val neighborhood: String, val distance: String,
    val score: Int, val totalRatings: Int, val isVerified: Boolean,
    val features: Map<String, Boolean>, val mapPosition: MapPosition,
    val photoUrl: String, val hours: String, val phone: String, val description: String,
    val remote: Boolean = false, val scoreKnown: Boolean = true, val mapPositionKnown: Boolean = true,
    val ratingsKnown: Boolean = true,
    val googlePlaceId: String? = null, val latitude: Double? = null, val longitude: Double? = null,
    val internalId: String? = null,
    val googleTypes: Set<String> = emptySet(),
) : java.io.Serializable
enum class ContributionType { CHECKLIST, PHOTO, REVIEW }
data class Contribution(
    val id: String, val type: ContributionType, val establishmentName: String,
    val category: String, val date: String, val points: Int, val verified: Boolean,
    val score: Int? = null, val photosCount: Int? = null, val comment: String? = null,
    val assessmentId: String? = null,
    val googlePlaceId: String? = null,
)
internal const val GENERIC_GOOGLE_PLACE_NAME = "Local Google Places"
data class Achievement(val id: String, val label: String, val emoji: String, val color: String)
data class AchievementProgress(val badge: Achievement, val unlocked: Boolean, val assessments: Pair<Int, Int>?)
data class MockProfile(
    val name: String, val initials: String, val username: String,
    val needs: List<AccessibilityNeed>, val totalContributions: Int, val totalPhotos: Int,
    val totalPoints: Int, val memberSince: String, val verifiedRatings: Int,
    val achievements: List<Achievement>,
    val accuracyPercent: Int? = null, val goldProgress: Pair<Int,Int>? = 35 to 50, val levelId: String? = null,
    val achievementProgress: List<AchievementProgress> = achievements.map { AchievementProgress(it, true, null) },
)
enum class ScoreBand(val label: String, val textColor: String, val background: String, val indicatorColor: String) {
    HIGH("Alta acessibilidade", "#1E8735", "#E6F4EA", "#34A853"),
    MEDIUM("Média acessibilidade", "#E37400", "#FEF7E0", "#F9AB00"),
    LOW("Baixa acessibilidade", "#C5221F", "#FCE8E6", "#FF6D00"),
    NONE("Sem acessibilidade", "#B31412", "#FCE8E6", "#EA4335"),
    UNRATED("Ainda não avaliado", "#5F6368", "#F1F3F4", "#9AA0A6");
    companion object {
        fun forScore(score: Int): ScoreBand = when {
            score >= 80 -> HIGH
            score >= 60 -> MEDIUM
            score >= 40 -> LOW
            else -> NONE
        }
    }
}

val Establishment.scoreBand: ScoreBand get() = if(scoreKnown) ScoreBand.forScore(score) else ScoreBand.UNRATED
val Establishment.unratedLabel: String get() = if(googlePlaceId!=null && !ratingsKnown) "Acessibilidade não carregada" else "Ainda não avaliado"
