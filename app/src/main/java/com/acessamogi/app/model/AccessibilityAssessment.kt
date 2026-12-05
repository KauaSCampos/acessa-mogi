package com.acessamogi.app.model

import kotlin.math.roundToInt

data class ChecklistCriterion(val id: String, val label: String, val featureKey: String)
data class ChecklistSection(val id: String, val title: String, val icon: String, val color: String,
                            val items: List<ChecklistCriterion>)

// Exact order, IDs, labels and groups from Figma Make's CHECKLIST_SECTIONS.
object AccessibilityChecklist {
    const val rewardPoints = 50
    val sections = listOf(
        ChecklistSection("access", "Acesso e Entrada", "DoorOpen", "#1A73E8", listOf(
            ChecklistCriterion("ramp", "Rampa de acesso", "ramp"),
            ChecklistCriterion("wide-entrance", "Entrada larga (mín. 80cm)", "wideEntrance"),
            ChecklistCriterion("tactile-floor", "Piso tátil de alerta", "tactileFloor"),
            ChecklistCriterion("accessible-parking", "Vaga de estacionamento acessível", "accessibleParking"),
            ChecklistCriterion("no-stairs", "Sem degraus na entrada", "noStairs"),
        )),
        ChecklistSection("circulation", "Circulação Interna", "MoveHorizontal", "#1565C0", listOf(
            ChecklistCriterion("elevator", "Elevador acessível", "elevator"),
        )),
        ChecklistSection("sanitation", "Sanitários", "Bath", "#0288D1", listOf(
            ChecklistCriterion("accessible-bathroom", "Banheiro adaptado (PCD)", "accessibleBathroom"),
        )),
        ChecklistSection("communication", "Comunicação Visual e Auditiva", "MessageSquare", "#34A853", listOf(
            ChecklistCriterion("braille", "Informações em Braille", "braille"),
            ChecklistCriterion("libras", "Atendimento em Libras", "libras"),
            ChecklistCriterion("visual-alert", "Alertas visuais (sirene luminosa)", "visualAlert"),
            ChecklistCriterion("audio-description", "Descrição de áudio", "audioDescription"),
        )),
        ChecklistSection("tech", "Tecnologia Assistiva", "Headphones", "#7B1FA2", listOf(
            ChecklistCriterion("induction-loop", "Loop de indução magnética", "inductionLoop"),
        )),
    )
    val criterionIds = sections.flatMap { it.items }.map { it.id }.toSet()
    fun score(selected: Set<String>): Int = ((selected.intersect(criterionIds).size / 12.0) * 100).roundToInt()
}

enum class AssessmentStatus { TEMPORARY_LOCAL, SAVED_REMOTE }

// Session-only record. No remote submission or points are implied by local completion.
data class AccessibilityAssessment(
    val id: String,
    val establishmentId: String,
    val selectedCriteria: Set<String>,
    val note: String,
    val createdAtEpochMillis: Long,
    val status: AssessmentStatus = AssessmentStatus.TEMPORARY_LOCAL,
    val serverScore: Int? = null,
    val serverReward: Int? = null,
) {
    val score: Int get() = serverScore ?: AccessibilityChecklist.score(selectedCriteria)
    val expectedRewardPoints: Int get() = AccessibilityChecklist.rewardPoints
    val creditedPoints: Int get() = serverReward ?: 0
}

data class ChecklistUiState(
    val establishmentId: String,
    val selectedCriteria: Set<String> = emptySet(),
    val expandedSections: Set<String> = setOf("access"),
    val note: String = "",
    val completedAssessment: AccessibilityAssessment? = null,
    val remote: Boolean = false, val loading: Boolean = false, val sending: Boolean = false,
    val assessmentId: String? = null, val revision: Int? = null, val locked: Boolean = false,
    val savedAttachments: List<String> = emptyList(),
    val newAttachments: List<LocalPhotoImage> = emptyList(),
    val importingAttachments: Boolean = false,
) {
    val score: Int get() = AccessibilityChecklist.score(selectedCriteria)
    val canComplete: Boolean get() = (remote || selectedCriteria.isNotEmpty()) &&
        !loading && !sending && !importingAttachments && completedAssessment == null
}

const val MAX_ASSESSMENT_ATTACHMENTS = 6
