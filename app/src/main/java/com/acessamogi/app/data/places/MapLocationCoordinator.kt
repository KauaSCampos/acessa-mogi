package com.acessamogi.app.data.places

/** Entry/gesture policy, independent of Android and GPS. Kept by the ViewModel. */
class MapLocationCoordinator {
    enum class Action { REQUEST_PERMISSION, LOCATE, USE_MOGI, KEEP_AREA, WAIT }
    private var visit: Int? = null
    private var resolved = false
    private var manuallyMoved = false
    private var active = false
    private var hadPermission = false
    private var generation = 0
    var permissionPending = false
        private set

    fun enter(visit: Int, granted: Boolean, askedBefore: Boolean): Action {
        active = true
        hadPermission = granted
        generation++
        if (this.visit != visit) {
            this.visit = visit
            resolved = false
            manuallyMoved = false
        }
        return when {
            permissionPending -> Action.WAIT
            resolved -> Action.KEEP_AREA
            granted -> Action.LOCATE
            !askedBefore -> { requestPermission(); Action.REQUEST_PERMISSION }
            else -> Action.USE_MOGI
        }
    }

    fun requestPermission() {
        permissionPending = true
        hadPermission = false
        manuallyMoved = false
        resolved = false
        generation++
    }

    fun permissionResult(granted: Boolean): Action {
        permissionPending = false
        val newlyGranted=granted && !hadPermission
        hadPermission=granted
        return when {
            !active -> Action.WAIT
            manuallyMoved -> Action.KEEP_AREA
            newlyGranted -> Action.LOCATE
            resolved -> Action.KEEP_AREA
            granted -> Action.LOCATE
            else -> Action.USE_MOGI
        }
    }

    fun beginLocation(): Int {
        generation++
        manuallyMoved = false
        resolved = false
        return generation
    }

    fun accepts(token: Int): Boolean = active && !manuallyMoved && token == generation
    fun resolved(token: Int) { if (accepts(token)) resolved = true }
    fun gesture() { generation++; manuallyMoved = true; resolved = true }
    fun leave() { active = false; generation++ }
}
