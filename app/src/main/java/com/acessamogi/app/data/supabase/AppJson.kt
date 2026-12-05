package com.acessamogi.app.data.supabase

import com.acessamogi.app.data.*
import com.acessamogi.app.model.*
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.*

internal fun JsonObject.text(key: String): String = this[key]?.jsonPrimitive?.contentOrNull ?: ""
internal fun JsonObject.number(key: String): Int = this[key]?.jsonPrimitive?.intOrNull ?: 0
internal fun JsonObject.flag(key: String): Boolean = this[key]?.jsonPrimitive?.booleanOrNull ?: false
internal fun JsonObject.requiredInt(key: String): Int = this[key]?.jsonPrimitive?.longOrNull
    ?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt() ?: throw DataException(DataProblem.CONTRACT)
internal fun JsonObject.requiredFlag(key: String): Boolean {
    val field=this[key] as? JsonPrimitive ?: throw DataException(DataProblem.CONTRACT)
    if(field.isString) throw DataException(DataProblem.CONTRACT)
    return field.booleanOrNull ?: throw DataException(DataProblem.CONTRACT)
}
internal fun JsonElement.rows(): List<JsonObject> = (this as? JsonArray)?.map { it.jsonObject }
    ?: throw DataException(DataProblem.CONTRACT)
internal fun json(vararg fields: Pair<String,JsonElement>): JsonObject = JsonObject(mapOf(*fields))
internal fun value(text: String) = JsonPrimitive(text)
internal fun needId(need: AccessibilityNeed) = when(need) {
    AccessibilityNeed.MOTOR -> "motor"; AccessibilityNeed.VISUAL -> "visual"; AccessibilityNeed.AUDITORY -> "auditory"
}
internal fun need(id: String): AccessibilityNeed? = AccessibilityNeed.entries.find { needId(it)==id }
internal fun stamp(value: String): Long = try { OffsetDateTime.parse(value).toInstant().toEpochMilli() } catch (_: Exception) { throw DataException(DataProblem.CONTRACT) }
internal fun date(value: String, pattern: String="dd/MM/yyyy") = DateTimeFormatter.ofPattern(pattern,Locale.forLanguageTag("pt-BR"))
    .withZone(ZoneId.of("America/Sao_Paulo")).format(Instant.ofEpochMilli(stamp(value)))

internal object AppJson {
    fun category(row: JsonObject): PlaceCategory {
        val style = when(row.text("id")) {
            "food" -> Triple("#EA4335","#FCE8E6","Utensils")
            "health" -> Triple("#1A73E8","#E8F0FE","HeartPulse")
            "shopping" -> Triple("#9334E6","#F3E8FD","ShoppingBag")
            "bank" -> Triple("#1967D2","#E8F0FE","Landmark")
            "pharmacy" -> Triple("#34A853","#E6F4EA","Pill")
            "education" -> Triple("#F9AB00","#FEF7E0","GraduationCap")
            "government" -> Triple("#00897B","#E0F2F1","Building2")
            else -> Triple("#5F6368","#F1F3F4","LayoutGrid")
        }
        return PlaceCategory(row.text("id"),row.text("label"),style.first,style.second,style.third)
    }
    fun establishment(row: JsonObject, features: List<JsonObject>): Establishment {
        val keys = AccessibilityChecklist.sections.flatMap { it.items }.associate { it.id to it.featureKey }
        val score = row["curated_score"]?.jsonPrimitive?.intOrNull
        if(score!=null && score !in 0..100) throw DataException(DataProblem.CONTRACT)
        val mapX = row["map_x"]?.jsonPrimitive?.intOrNull
        val mapY = row["map_y"]?.jsonPrimitive?.intOrNull
        return Establishment(row.text("id"),row.text("name"),row.text("category_id"),row.text("category_label"),
            row.text("address"),row.text("neighborhood"),"",score ?: 0,row.number("curated_ratings_count"),row.flag("is_verified"),
            features.filter { it.text("establishment_id")==row.text("id") }.mapNotNull {
                keys[it.text("criterion_id")]?.let { key -> key to it.requiredFlag("present") }
            }.toMap(),MapPosition(mapX ?: 0,mapY ?: 0),row.text("cover_url"),row.text("hours"),row.text("phone"),row.text("description"),
            remote=true, scoreKnown=score!=null, mapPositionKnown=mapX!=null && mapY!=null,
            ratingsKnown=row["curated_ratings_count"]?.jsonPrimitive?.intOrNull!=null)
    }
    fun profile(row: JsonObject, stats: JsonObject, needs: List<JsonObject>, achievements: List<JsonObject>): MockProfile {
        val progress = achievements.map {
            if (!it.text("color").matches(Regex("#[0-9a-fA-F]{6}"))) throw DataException(DataProblem.CONTRACT)
            val badge = Achievement(it.text("id"), it.text("label"), it.text("emoji"), it.text("color"))
            val target = it["assessment_threshold"]?.jsonPrimitive?.intOrNull
            AchievementProgress(badge, it.text("unlocked_at").isNotEmpty(), target?.let { count ->
                it.requiredInt("current_assessments") to count
            })
        }
        val gold = progress.find { it.badge.id == "gold" && !it.unlocked }
        return MockProfile(row.text("name"),row.text("initials"),row.text("username"),needs.mapNotNull { need(it.text("need_id")) },
            stats.requiredInt("total_assessments"),stats.requiredInt("total_photos"),stats.requiredInt("total_points"),date(stats.text("member_since"),"MMM yyyy"),
            stats.requiredInt("verified_ratings"),progress.filter { it.unlocked }.map { it.badge },
            accuracyPercent=stats.requiredInt("assessment_accuracy_percent").also { if(it>100) throw DataException(DataProblem.CONTRACT) },
            goldProgress=gold?.assessments, levelId=stats.text("level_id").ifEmpty { null },
            achievementProgress=progress)
    }
    fun history(row: JsonObject, googlePlaceId: String? = null) = Contribution(row.text("id"),when(row.text("kind")) {
        "checklist" -> ContributionType.CHECKLIST; "photo" -> ContributionType.PHOTO; "review" -> ContributionType.REVIEW
        else -> throw DataException(DataProblem.CONTRACT)
    },row.text("establishment_name"),row.text("category_label"),date(row.text("created_at")),row.requiredInt("points"),row.flag("verified"),
        score=row["checklist_score"]?.jsonPrimitive?.intOrNull ?: row["written_review_score"]?.jsonPrimitive?.intOrNull,
        photosCount=if(row.text("kind")=="photo") row.number("photos_count") else null,
        comment=row.text("comment").ifEmpty { null },assessmentId=row.text("assessment_id").ifEmpty { null },
        googlePlaceId=googlePlaceId)
    fun assessment(row: JsonObject, answers: List<JsonObject>): SavedAssessment {
        if (answers.map { it.text("criterion_id") }.toSet()!=AccessibilityChecklist.criterionIds || answers.size!=12) throw DataException(DataProblem.CONTRACT)
        answers.forEach { it.requiredFlag("present") }
        val score = row.requiredInt("score")
        if(score !in 0..100 || row.requiredInt("revision")<1) throw DataException(DataProblem.CONTRACT)
        return SavedAssessment(row.text("id"),row.text("establishment_id"),answers.filter { it.flag("present") }.map { it.text("criterion_id") }.toSet(),
            row.text("note"),row.number("revision"),score,stamp(row.text("created_at")))
    }
    fun review(row: JsonObject) = CommunityReview(row.text("id"),row.text("public_name"),row.text("public_initials"),
        need(row.text("shared_need_id")),date(row.text("created_at")),row.number("score"),row.text("establishment_id"),row.text("comment"))
}
