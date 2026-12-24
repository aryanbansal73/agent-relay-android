package dev.agentrelay.app

import dev.agentrelay.app.data.Fleet
import dev.agentrelay.app.data.Feed
import dev.agentrelay.app.data.obj
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MachinesTest {
    @Test fun showsEachMachinesSignInInPlainWords() {
        val fleet = sampleFleet()
        assertEquals(listOf("desktop-a", "laptop-b"), fleet.machines.map { it.name })  // not the built-in one
        assertEquals("Signed in", fleet.machines[0].agents.single().status)
        val codex = fleet.machines[1].agents.single()
        assertTrue(codex.signedOut && codex.onPlan)
        assertEquals("Signed out", codex.status)
        assertEquals(listOf("laptop-b"), fleet.plans[1].machines)
    }

    @Test fun worksWithoutAccountsOrNewFields() {
        assertEquals(Fleet(emptyList(), emptyList()), Fleet.from(JsonObject(emptyMap()), null))
        assertEquals(emptyList<String>(), Feed.from(Json.parseToJsonElement("""{"paused": false}""").obj()).signedOut)
    }

    @Test fun homeNamesTheMachineThatIsSignedOut() {
        val feed = Feed.from(Json.parseToJsonElement("""{"signed_out": [{"worker_id": "laptop-b", "adapter": "codex"}]}""").obj())
        assertEquals(listOf("Codex on laptop-b"), feed.signedOut)
    }
}
