package com.acessamogi.app.data

import androidx.compose.runtime.mutableStateMapOf
import com.acessamogi.app.model.Contribution
import com.acessamogi.app.model.Establishment
import com.acessamogi.app.model.GENERIC_GOOGLE_PLACE_NAME

/** Display names observed in Places on this device, keyed by provider identity. */
class HistoryPlaceNames(
    initial: Map<String, String> = emptyMap(),
    private val persist: (String, String) -> Unit = { _, _ -> },
) {
    private val names = mutableStateMapOf<String, String>().apply { putAll(initial) }

    internal fun remember(place: Establishment) {
        val id = place.googlePlaceId ?: return
        val name = place.name.trim()
        if (name.isBlank() || name == GENERIC_GOOGLE_PLACE_NAME || names[id] == name) return
        names[id] = name
        persist(id, name)
    }

    internal fun display(contribution: Contribution): Contribution {
        if (contribution.establishmentName != GENERIC_GOOGLE_PLACE_NAME) return contribution
        val id = contribution.googlePlaceId ?: return contribution
        val name = names[id] ?: return contribution
        return contribution.copy(establishmentName = name)
    }
}
