package com.acessamogi.app

import com.acessamogi.app.data.places.MapLocationCoordinator
import com.acessamogi.app.data.places.MapLocationCoordinator.Action
import org.junit.Assert.*
import org.junit.Test

class MapLocationCoordinatorTest {
    @Test fun firstEntryAsksPermissionAndWaitsDuringRecreation() {
        val flow=MapLocationCoordinator()
        assertEquals(Action.REQUEST_PERMISSION,flow.enter(0,false,false))
        assertTrue(flow.permissionPending)
        flow.leave()
        assertEquals(Action.WAIT,flow.enter(0,false,true))
        assertEquals(Action.LOCATE,flow.permissionResult(true))
        assertFalse(flow.permissionPending)
    }
    @Test fun denialFallsBackAndIsNotAutomaticallyRequestedOnNextVisit() {
        val flow=MapLocationCoordinator()
        flow.enter(0,false,false)
        assertEquals(Action.USE_MOGI,flow.permissionResult(false))
        val token=flow.beginLocation(); flow.resolved(token)
        flow.leave()
        assertEquals(Action.USE_MOGI,flow.enter(1,false,true))
        assertFalse(flow.permissionPending)
    }
    @Test fun grantedPermissionLocatesOnEachNewMapVisitWithoutPrompt() {
        val flow=MapLocationCoordinator()
        assertEquals(Action.LOCATE,flow.enter(0,true,false))
        val token=flow.beginLocation(); flow.resolved(token); flow.leave()
        assertEquals(Action.LOCATE,flow.enter(1,true,true))
        assertFalse(flow.permissionPending)
    }
    @Test fun returningFromDetailsOrRotationKeepsResolvedArea() {
        val flow=MapLocationCoordinator()
        flow.enter(0,true,true)
        val token=flow.beginLocation(); flow.resolved(token); flow.leave()
        assertEquals(Action.KEEP_AREA,flow.enter(0,true,true))
    }
    @Test fun gestureRejectsLateLocationAndPreservesManualArea() {
        val flow=MapLocationCoordinator()
        flow.enter(0,true,true)
        val token=flow.beginLocation()
        flow.gesture()
        assertFalse(flow.accepts(token))
        flow.resolved(token); flow.leave()
        assertEquals(Action.KEEP_AREA,flow.enter(0,true,true))
    }
    @Test fun explicitLocationButtonCanRecenterAfterManualMovement() {
        val flow=MapLocationCoordinator()
        flow.enter(0,true,true)
        val old=flow.beginLocation(); flow.gesture()
        val fresh=flow.beginLocation()
        assertFalse(flow.accepts(old)); assertTrue(flow.accepts(fresh))
    }
    @Test fun leavingMapRejectsPendingLocation() {
        val flow=MapLocationCoordinator()
        flow.enter(0,true,true)
        val token=flow.beginLocation(); flow.leave()
        assertFalse(flow.accepts(token))
    }
    @Test fun manualPermissionRetryAfterDenialIsAllowed() {
        val flow=MapLocationCoordinator()
        flow.enter(0,false,true)
        val fallback=flow.beginLocation(); flow.resolved(fallback)
        flow.requestPermission()
        assertEquals(Action.LOCATE,flow.permissionResult(true))
        assertFalse(flow.accepts(fallback))
    }
    @Test fun permissionResultAfterLeavingDoesNotMoveMap() {
        val flow=MapLocationCoordinator()
        flow.enter(0,false,false); flow.leave()
        assertEquals(Action.WAIT,flow.permissionResult(true))
        assertFalse(flow.permissionPending)
    }
    @Test fun locationCancelledByRotationIsRetriedWithoutPermissionPrompt() {
        val flow=MapLocationCoordinator()
        flow.enter(0,true,true)
        val old=flow.beginLocation(); flow.leave()
        assertEquals(Action.LOCATE,flow.enter(0,true,true))
        assertFalse(flow.accepts(old)); assertTrue(flow.accepts(flow.beginLocation()))
    }
    @Test fun restoredPermissionResultCanReplaceFallbackAfterProcessRecreation() {
        val restored=MapLocationCoordinator()
        assertEquals(Action.USE_MOGI,restored.enter(0,false,true))
        val fallback=restored.beginLocation(); restored.resolved(fallback)
        assertEquals(Action.LOCATE,restored.permissionResult(true))
    }
}
