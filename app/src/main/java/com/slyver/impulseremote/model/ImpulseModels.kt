package com.slyver.impulseremote.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

fun JsonElement.asKeyString(): String =
    (this as? JsonPrimitive)?.contentOrNull ?: this.toString()

@Serializable
data class ImpulseGame(
    val game: JsonElement = JsonPrimitive(""),
    val name: String = "",
    val favorite: Boolean = false,
    val startable: Boolean = false,
    val live: Boolean = false,
    val open: Boolean = false,
    val art: Boolean = false
)

@Serializable
data class CheatControl(
    val kind: String = "none",
    val min: Double? = null,
    val max: Double? = null,
    val step: Double = 1.0,
    val apply: Boolean = false,
    val options: List<String> = emptyList()
)

@Serializable
data class CheatRow(
    val name: String = "",
    val description: String? = null,
    val pinned: Boolean = false,
    val control: CheatControl = CheatControl()
)

@Serializable
data class CheatSection(
    val name: String = "",
    val pinned: Boolean = false,
    val cheats: List<Int> = emptyList()
)

@Serializable
data class CheatCollection(
    val name: String = ""
)

@Serializable
data class TrainerBody(
    val state: String = "none",
    val why: String? = null,
    val cheats: List<CheatRow> = emptyList(),
    val sections: List<CheatSection> = emptyList(),
    val collections: List<CheatCollection> = emptyList()
)

@Serializable
data class TrainerPayload(
    val game: JsonElement = JsonPrimitive(""),
    val sheet: JsonElement? = null,
    val trainer: TrainerBody = TrainerBody()
)

@Serializable
data class RunState(
    val state: String = "idle",
    val game: JsonElement? = null,
    val since: Long? = null
)

@Serializable
data class HelloState(
    val version: Int = 2,
    val accent: String? = null
)

data class NoteToast(
    val id: Long,
    val text: String
)

enum class LinkStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    REFUSED
}

data class ImpulseUiState(
    val host: String = "",
    val linkStatus: LinkStatus = LinkStatus.DISCONNECTED,
    val statusDetail: String = "Not connected",
    val hello: HelloState? = null,
    val games: List<ImpulseGame> = emptyList(),
    val trainer: TrainerPayload? = null,
    val valuesSheet: JsonElement? = null,
    val values: List<Double?> = emptyList(),
    val run: RunState? = null,
    val notes: List<NoteToast> = emptyList(),
    val keepScreenAwake: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val isScanningLan: Boolean = false,
    val discoveredHosts: List<String> = emptyList()
) {
    val activeGame: ImpulseGame?
        get() = games.firstOrNull { it.game == trainer?.game }

    val runningGame: ImpulseGame?
        get() = games.firstOrNull {
            run?.game == it.game && (run.state == "live" || run.state == "starting")
        }

    val isOnline: Boolean
        get() = linkStatus == LinkStatus.CONNECTED

    val isTrainerLive: Boolean
        get() = isOnline && run?.state == "live" && run.game == trainer?.game

    val activeValues: List<Double?>?
        get() = if (valuesSheet != null && valuesSheet == trainer?.sheet) values else null
}
