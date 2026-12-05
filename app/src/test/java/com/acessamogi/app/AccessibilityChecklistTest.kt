package com.acessamogi.app

import com.acessamogi.app.model.*
import com.acessamogi.app.ui.main.MainTab
import com.acessamogi.app.ui.main.MainViewModel
import org.junit.Assert.*
import org.junit.Test

class AccessibilityChecklistTest {
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()
    private fun model(id: String = "1") = MainViewModel().apply { openEstablishment(id); openChecklist() }

    @Test fun criteriaMatchTheTwelvePrototypeIdsAndGroups() {
        assertEquals(listOf(5, 1, 1, 4, 1), AccessibilityChecklist.sections.map { it.items.size })
        assertEquals(listOf("access", "circulation", "sanitation", "communication", "tech"), AccessibilityChecklist.sections.map { it.id })
        assertEquals(setOf("ramp", "wide-entrance", "tactile-floor", "accessible-parking", "no-stairs",
            "elevator", "accessible-bathroom", "braille", "libras", "visual-alert", "audio-description", "induction-loop"), AccessibilityChecklist.criterionIds)
        assertEquals(12, AccessibilityChecklist.sections.flatMap { it.items }.map { it.featureKey }.distinct().size)
    }

    @Test fun scoresRoundCorrectlyForEveryPossibleCount() {
        val expected = listOf(0, 8, 17, 25, 33, 42, 50, 58, 67, 75, 83, 92, 100)
        val ids = AccessibilityChecklist.criterionIds.toList()
        expected.forEachIndexed { count, score -> assertEquals(score, AccessibilityChecklist.score(ids.take(count).toSet())) }
        assertEquals(0, AccessibilityChecklist.score(setOf("invalid")))
        assertEquals(ScoreBand.NONE, ScoreBand.forScore(0))
        assertEquals(ScoreBand.LOW, ScoreBand.forScore(50))
        assertEquals(ScoreBand.MEDIUM, ScoreBand.forScore(75))
        assertEquals(ScoreBand.HIGH, ScoreBand.forScore(100))
    }

    @Test fun startsEmptyWithOnlyAccessExpandedAndNoCompletionAllowed() {
        val model = model()
        assertEquals("1", model.checklist?.establishmentId)
        assertEquals(emptySet<String>(), model.checklist?.selectedCriteria)
        assertEquals(setOf("access"), model.checklist?.expandedSections)
        assertEquals(0, model.checklist?.score)
        assertFalse(model.checklist!!.canComplete)
        model.completeChecklistLocally()
        assertTrue(model.temporaryAssessments.isEmpty())
        assertNull(model.checklist?.completedAssessment)
    }

    @Test fun criteriaToggleIndependentlyAndInvalidIdsAreIgnored() {
        val model = model()
        model.toggleCriterion("ramp")
        model.toggleCriterion("braille")
        assertEquals(17, model.checklist?.score)
        model.toggleCriterion("ramp")
        model.toggleCriterion("invalid")
        assertEquals(setOf("braille"), model.checklist?.selectedCriteria)
        model.toggleCriterion("braille")
        assertEquals(0, model.checklist?.score)
        assertFalse(model.checklist!!.canComplete)
    }

    @Test fun sectionsExpandIndependentlyWithoutChangingSelections() {
        val model = model()
        model.toggleCriterion("ramp")
        model.toggleChecklistSection("communication")
        model.toggleChecklistSection("access")
        model.toggleChecklistSection("invalid")
        assertEquals(setOf("communication"), model.checklist?.expandedSections)
        assertEquals(setOf("ramp"), model.checklist?.selectedCriteria)
    }

    @Test fun completionCapturesTheCorrectEstablishmentCriteriaAndNoteWithoutCreditingPoints() {
        val model = model("2")
        val profile = model.profile
        val history = model.contributions
        val reviews = model.detailReviews
        model.toggleCriterion("libras")
        model.toggleCriterion("ramp")
        model.updateAssessmentNote("Intérprete na recepção.")
        model.completeChecklistLocally()
        val result = model.temporaryAssessments.single()
        assertEquals("2", result.establishmentId)
        assertEquals(setOf("libras", "ramp"), result.selectedCriteria)
        assertEquals("Intérprete na recepção.", result.note)
        assertEquals(17, result.score)
        assertEquals(AssessmentStatus.TEMPORARY_LOCAL, result.status)
        assertEquals(50, result.expectedRewardPoints)
        assertEquals(0, result.creditedPoints)
        assertTrue(result.id.isNotBlank())
        assertTrue(result.createdAtEpochMillis > 0)
        assertEquals(result, model.checklist?.completedAssessment)
        assertEquals(profile, model.profile)
        assertEquals(history, model.contributions)
        assertEquals(reviews, model.detailReviews)
    }

    @Test fun repeatedCompletionAndEditsAfterCompletionDoNotDuplicateOrMutateResult() {
        val model = model()
        model.toggleCriterion("ramp")
        model.completeChecklistLocally()
        val before = model.checklist
        model.completeChecklistLocally()
        model.toggleCriterion("braille")
        model.updateAssessmentNote("late")
        model.toggleChecklistSection("tech")
        assertEquals(1, model.temporaryAssessments.size)
        assertEquals(before, model.checklist)
    }

    @Test fun backDiscardsDraftAndReturnsToSameDetailsThenOriginalSearch() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("Banco")
        model.toggleSearchCategory("bank")
        model.toggleFilter("ramp")
        model.toggleFilters()
        val before = model.uiState
        model.openEstablishment("4")
        model.openChecklist()
        model.toggleCriterion("braille")
        model.updateAssessmentNote("rascunho")
        model.navigateBack()
        assertNull(model.checklist)
        assertEquals("4", model.detailPlace?.id)
        assertTrue(model.temporaryAssessments.isEmpty())
        model.openChecklist()
        assertTrue(model.checklist!!.selectedCriteria.isEmpty())
        assertEquals("", model.checklist?.note)
        model.navigateBack()
        model.navigateBack()
        assertEquals(before, model.uiState)
    }

    @Test fun completedLocalResultsSurviveBackWithinSessionButNotANewSession() {
        val model = model()
        model.toggleCriterion("ramp")
        model.completeChecklistLocally()
        model.navigateBack()
        assertNull(model.checklist)
        assertEquals("1", model.detailPlace?.id)
        assertEquals(1, model.temporaryAssessments.size)
        assertTrue(MainViewModel().temporaryAssessments.isEmpty())
    }

    @Test fun aStaleConfirmationCannotCloseAnotherDraft() {
        val model = model()
        model.toggleCriterion("ramp")
        model.completeChecklistLocally()
        val id = model.temporaryAssessments.single().id
        model.finishChecklistConfirmation(id)
        assertNull(model.checklist)
        assertEquals("1", model.detailPlace?.id)
        model.openEstablishment("2")
        model.openChecklist()
        model.finishChecklistConfirmation(id)
        assertEquals("2", model.checklist?.establishmentId)
    }

    @Test fun openingAnotherPlaceResetsDraftAndAssociatesNextResultWithNewPlace() {
        val model = model()
        model.toggleCriterion("ramp")
        model.openEstablishment("4")
        assertNull(model.checklist)
        model.openChecklist()
        assertEquals(0, model.checklist?.score)
        model.toggleCriterion("braille")
        model.completeChecklistLocally()
        assertEquals("4", model.temporaryAssessments.single().establishmentId)
        assertEquals(setOf("braille"), model.temporaryAssessments.single().selectedCriteria)
    }

    @Test fun cannotStartWithoutDetailsAndSwitchingTabsDiscardsDraft() {
        val model = MainViewModel()
        model.openChecklist()
        assertNull(model.checklist)
        model.openEstablishment("1")
        model.openChecklist()
        model.toggleCriterion("ramp")
        model.selectTab(MainTab.HISTORY)
        assertNull(model.checklist)
        assertNull(model.detailPlace)
        assertTrue(model.temporaryAssessments.isEmpty())
    }
}
