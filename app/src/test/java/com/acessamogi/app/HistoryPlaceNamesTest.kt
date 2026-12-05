package com.acessamogi.app

import com.acessamogi.app.data.HistoryPlaceNames
import com.acessamogi.app.data.MockRepository
import com.acessamogi.app.model.Contribution
import com.acessamogi.app.model.ContributionType
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryPlaceNamesTest {
    @Test fun matchesOnlyTheGoogleIdAndRestoresDisplayNameInANewInstance() {
        val saved = mutableMapOf<String, String>()
        val cache = HistoryPlaceNames { id, name -> saved[id] = name }
        val place = MockRepository.establishments.first().copy(
            googlePlaceId = "place-one", name = "Bunkyo Centro Esportivo",
        )
        val history = Contribution("photo-one", ContributionType.PHOTO, "Local Google Places",
            "Local", "18/11/2026", 10, false, photosCount = 1, googlePlaceId = "place-one")
        cache.remember(place)
        cache.remember(place.copy(name = "Local Google Places"))
        val restored = HistoryPlaceNames(saved)
        assertEquals(history.copy(establishmentName = place.name), restored.display(history))
        val unrelated = history.copy(googlePlaceId = "place-two")
        assertEquals(unrelated, restored.display(unrelated))
        val reviewed = history.copy(establishmentName = "Nome oficial corrigido")
        assertEquals(reviewed, restored.display(reviewed))
    }
}
