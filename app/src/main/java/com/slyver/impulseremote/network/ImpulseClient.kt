package com.slyver.impulseremote.network

import android.content.Context
import android.net.Uri
import android.util.Log
import com.slyver.impulseremote.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "ImpulseClient"
private const val PREFS_NAME = "impulse_remote_prefs"
private const val KEY_HOST = "host"
private const val KEY_COOKIES = "cookies"
private const val KEY_AWAKE = "keep_awake"
private const val KEY_HAPTICS = "haptics"
const val DEFAULT_HOST = ""

class PersistentCookieJar(context: Context) : CookieJar {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private val cookieStore = mutableMapOf<String, MutableList<Cookie>>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val hostKey = "${url.host}:${url.port}"
            val existing = cookieStore.getOrPut(hostKey) { mutableListOf() }
            for (c in cookies) {
                existing.removeAll { it.name == c.name }
                if (c.value.isNotEmpty()) {
                    existing.add(c)
                }
            }
            persistToPrefs()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val hostKey = "${url.host}:${url.port}"
            return cookieStore[hostKey]?.toList()
                ?: cookieStore.entries.firstOrNull { it.key.startsWith("${url.host}:") }?.value?.toList()
                ?: emptyList()
        }
    }

    fun saveRawSetCookieHeaders(hostPort: String, setCookies: List<String>) {
        if (setCookies.isEmpty()) return
        synchronized(lock) {
            val host = hostPort.substringBefore(":")
            val existing = cookieStore.getOrPut(hostPort) { mutableListOf() }
            for (header in setCookies) {
                val firstPart = header.substringBefore(";").trim()
                val eq = firstPart.indexOf('=')
                if (eq <= 0) continue
                val name = firstPart.substring(0, eq).trim()
                val value = firstPart.substring(eq + 1).trim()
                existing.removeAll { it.name == name }
                if (value.isNotEmpty()) {
                    try {
                        existing.add(
                            Cookie.Builder()
                                .name(name)
                                .value(value)
                                .domain(host)
                                .path("/")
                                .build()
                        )
                    } catch (_: Exception) {}
                }
            }
            persistToPrefs()
        }
    }

    fun getCookieHeader(hostPort: String): String? {
        synchronized(lock) {
            val list = cookieStore[hostPort]
                ?: cookieStore.entries.firstOrNull { it.key.startsWith(hostPort.substringBefore(":") + ":") }?.value
                ?: return null
            if (list.isEmpty()) return null
            return list.joinToString("; ") { "${it.name}=${it.value}" }
        }
    }

    private fun persistToPrefs() {
        val raw = cookieStore.entries.joinToString("\n") { (hostKey, cookies) ->
            val pairs = cookies.joinToString(";") { "${it.name}=${it.value}" }
            "$hostKey|$pairs"
        }
        prefs.edit().putString(KEY_COOKIES, raw).apply()
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString(KEY_COOKIES, null) ?: return
        for (line in raw.lines()) {
            val parts = line.split("|", limit = 2)
            if (parts.size != 2) continue
            val hostKey = parts[0]
            val host = hostKey.substringBefore(":")
            val list = mutableListOf<Cookie>()
            for (pair in parts[1].split(";")) {
                val kv = pair.split("=", limit = 2)
                if (kv.size == 2 && kv[0].isNotBlank()) {
                    try {
                        list.add(
                            Cookie.Builder()
                                .name(kv[0])
                                .value(kv[1])
                                .domain(host)
                                .path("/")
                                .build()
                        )
                    } catch (_: Exception) {}
                }
            }
            if (list.isNotEmpty()) {
                cookieStore[hostKey] = list
            }
        }
    }
}

class ImpulseClient(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val cookieJar = PersistentCookieJar(appContext)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Required for long-lived WebSockets
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val noteCounter = AtomicLong(0)

    private val _state = MutableStateFlow(
        ImpulseUiState(
            host = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST,
            keepScreenAwake = prefs.getBoolean(KEY_AWAKE, true),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true)
        )
    )
    val state: StateFlow<ImpulseUiState> = _state.asStateFlow()

    @Volatile
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var reconnectDelayMs: Long = 1000L
    private var shouldBeConnected: Boolean = false

    fun setKeepScreenAwake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AWAKE, enabled).apply()
        _state.update { it.copy(keepScreenAwake = enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        _state.update { it.copy(hapticsEnabled = enabled) }
    }

    fun artUrl(gameId: JsonElement): String {
        val h = normalizeHost(_state.value.host)
        return "http://$h/art/${Uri.encode(gameId.asKeyString())}"
    }

    fun connect(hostOverride: String? = null) {
        val raw = (hostOverride ?: _state.value.host).trim()
        if (raw.isEmpty()) {
            _state.update {
                it.copy(
                    linkStatus = LinkStatus.DISCONNECTED,
                    statusDetail = "Scan the QR code in Impulse to pair"
                )
            }
            return
        }
        val targetHost = normalizeHost(raw)
        prefs.edit().putString(KEY_HOST, targetHost).apply()
        _state.update {
            it.copy(
                host = targetHost,
                linkStatus = LinkStatus.CONNECTING,
                statusDetail = "Connecting to $targetHost..."
            )
        }
        shouldBeConnected = true
        reconnectDelayMs = 1000L
        openWebSocket(targetHost)
    }

    fun disconnect() {
        shouldBeConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        val ws = webSocket
        webSocket = null
        ws?.close(1000, "User disconnect")
        _state.update {
            it.copy(
                linkStatus = LinkStatus.DISCONNECTED,
                statusDetail = "Disconnected",
                run = null,
                values = emptyList()
            )
        }
    }

    /**
     * Handles either a full Impulse QR URL (`http://192.168.1.10:8742/#<token>`)
     * or a plain host (`192.168.1.10:8742`).
     */
    fun pairFromQrOrUrl(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        scope.launch {
            try {
                val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                    trimmed
                } else {
                    "http://$trimmed"
                }
                val uri = Uri.parse(withScheme)
                val host = uri.host ?: return@launch
                val port = if (uri.port > 0) uri.port else 8742
                val hostPort = "$host:$port"
                val token = uri.fragment?.trim().orEmpty()

                prefs.edit().putString(KEY_HOST, hostPort).apply()
                _state.update {
                    it.copy(
                        host = hostPort,
                        linkStatus = LinkStatus.CONNECTING,
                        statusDetail = if (token.isNotEmpty()) "Pairing with $hostPort..." else "Connecting to $hostPort..."
                    )
                }

                if (token.isNotEmpty()) {
                    val req = Request.Builder()
                        .url("http://$hostPort/pair")
                        .header("Origin", "http://$hostPort")
                        .header("Referer", "http://$hostPort/")
                        .post(token.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                        .build()

                    val ok = try {
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                cookieJar.saveRawSetCookieHeaders(hostPort, resp.headers("Set-Cookie"))
                                true
                            } else {
                                Log.w(TAG, "Pair POST HTTP ${resp.code}")
                                false
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Pair POST failed: ${e.message}")
                        false
                    }

                    if (!ok) {
                        _state.update {
                            it.copy(
                                linkStatus = LinkStatus.REFUSED,
                                statusDetail = "Pairing refused — scan a fresh QR code in Impulse"
                            )
                        }
                        return@launch
                    }
                    pushNote("Paired with $hostPort")
                }

                shouldBeConnected = true
                reconnectDelayMs = 1000L
                openWebSocket(hostPort)
            } catch (e: Exception) {
                Log.e(TAG, "pairFromQrOrUrl error", e)
                _state.update {
                    it.copy(
                        linkStatus = LinkStatus.DISCONNECTED,
                        statusDetail = "Invalid address or QR code"
                    )
                }
            }
        }
    }

    fun scanLanForImpulse() {
        if (_state.value.isScanningLan) return
        scope.launch {
            _state.update { it.copy(isScanningLan = true, discoveredHosts = emptyList()) }
            try {
                val prefixes = getLocalIpv4Subnets()
                val found = mutableListOf<String>()
                coroutineScope {
                    val jobs = mutableListOf<Deferred<String?>>()
                    for (prefix in prefixes) {
                        for (i in 1..254) {
                            val ip = "$prefix.$i"
                            jobs.add(async(Dispatchers.IO) {
                                probeImpulsePort(ip, 8742)
                            })
                        }
                    }
                    for (job in jobs) {
                        val hit = job.await()
                        if (hit != null) {
                            synchronized(found) { found.add(hit) }
                        }
                    }
                }
                _state.update {
                    it.copy(
                        isScanningLan = false,
                        discoveredHosts = found.distinct()
                    )
                }
                if (found.isEmpty()) {
                    pushNote("No Impulse server found on LAN (port 8742)")
                } else {
                    pushNote("Found Impulse at ${found.first()}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "LAN scan error", e)
                _state.update { it.copy(isScanningLan = false) }
            }
        }
    }

    private fun probeImpulsePort(ip: String, port: Int): String? {
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(ip, port), 220)
                "$ip:$port"
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getLocalIpv4Subnets(): List<String> {
        val subnets = mutableSetOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val parts = addr.hostAddress?.split(".") ?: continue
                        if (parts.size == 4) {
                            subnets.add("${parts[0]}.${parts[1]}.${parts[2]}")
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        if (subnets.isEmpty()) subnets.add("192.168.1")
        return subnets.toList()
    }

    private fun openWebSocket(hostPort: String) {
        reconnectJob?.cancel()
        reconnectJob = null

        val old = webSocket
        webSocket = null
        old?.close(1000, "Reconnecting")

        val reqBuilder = Request.Builder()
            .url("ws://$hostPort/ws")
            .header("Origin", "http://$hostPort")
        cookieJar.getCookieHeader(hostPort)?.let { cookie ->
            reqBuilder.header("Cookie", cookie)
        }

        var opened = false
        val listener = object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (webSocket !== ws) return
                opened = true
                reconnectDelayMs = 1000L
                _state.update {
                    it.copy(
                        linkStatus = LinkStatus.CONNECTED,
                        statusDetail = "Connected to $hostPort"
                    )
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (webSocket !== ws) return
                handleMessage(text)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                handleDrop(ws, opened, code, reason)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                if (code == 401 || code == 403) {
                    if (webSocket === ws) {
                        webSocket = null
                        shouldBeConnected = false
                        _state.update {
                            it.copy(
                                linkStatus = LinkStatus.REFUSED,
                                statusDetail = "Not paired — scan QR code in Impulse"
                            )
                        }
                    }
                    return
                }
                handleDrop(ws, opened, code, t.message ?: "Connection failed")
            }
        }

        webSocket = httpClient.newWebSocket(reqBuilder.build(), listener)
    }

    private fun handleDrop(ws: WebSocket, wasOpened: Boolean, code: Int, reason: String) {
        if (webSocket !== ws) return
        webSocket = null

        val nextStatus = if (wasOpened && shouldBeConnected) LinkStatus.CONNECTING else LinkStatus.DISCONNECTED
        val detail = if (shouldBeConnected) {
            "Offline ($reason) — retrying..."
        } else {
            "Disconnected"
        }

        _state.update {
            it.copy(
                linkStatus = nextStatus,
                statusDetail = detail,
                run = null,
                values = emptyList()
            )
        }

        if (shouldBeConnected) {
            val delayNow = if (wasOpened) 1000L else reconnectDelayMs
            reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(8000L)
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(delayNow)
                if (shouldBeConnected && webSocket == null) {
                    openWebSocket(_state.value.host)
                }
            }
        }
    }

    private fun handleMessage(raw: String) {
        try {
            val obj = json.parseToJsonElement(raw).jsonObject
            when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                "hello" -> {
                    val hello = HelloState(
                        version = obj["version"]?.jsonPrimitive?.intOrNull ?: 2,
                        accent = obj["accent"]?.jsonPrimitive?.contentOrNull
                    )
                    _state.update { it.copy(hello = hello) }
                }

                "library" -> {
                    val gamesEl = obj["games"]
                    val games = if (gamesEl != null) {
                        json.decodeFromJsonElement<List<ImpulseGame>>(gamesEl)
                    } else emptyList()
                    _state.update { it.copy(games = games) }
                }

                "trainer" -> {
                    val payload = json.decodeFromJsonElement<TrainerPayload>(obj)
                    _state.update { it.copy(trainer = payload) }
                }

                "values" -> {
                    val sheet = obj["sheet"]
                    val arr = obj["values"] as? JsonArray
                    val parsed = arr?.map { el ->
                        when {
                            el is JsonNull -> null
                            el is JsonPrimitive && el.booleanOrNull != null -> if (el.boolean) 1.0 else 0.0
                            el is JsonPrimitive -> el.doubleOrNull
                            else -> null
                        }
                    } ?: emptyList()
                    _state.update { it.copy(valuesSheet = sheet, values = parsed) }
                }

                "run" -> {
                    val run = json.decodeFromJsonElement<RunState>(obj)
                    _state.update { it.copy(run = run) }
                }

                "note" -> {
                    val text = obj["text"]?.jsonPrimitive?.contentOrNull ?: return
                    pushNote(text)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse WS message: ${e.message}")
        }
    }

    private fun pushNote(text: String) {
        val toast = NoteToast(noteCounter.incrementAndGet(), text)
        _state.update { it.copy(notes = (it.notes + toast).takeLast(3)) }
        scope.launch {
            delay(3800)
            _state.update { st -> st.copy(notes = st.notes.filterNot { it.id == toast.id }) }
        }
    }

    private fun sendJson(obj: JsonObject) {
        val ws = webSocket ?: return
        ws.send(obj.toString())
    }

    // --- Outgoing Impulse Remote Protocol Commands ---

    fun openGame(gameId: JsonElement) = sendJson(buildJsonObject {
        put("type", "open")
        put("game", gameId)
    })

    fun startGame(gameId: JsonElement) = sendJson(buildJsonObject {
        put("type", "start")
        put("game", gameId)
    })

    fun stopGame(gameId: JsonElement) = sendJson(buildJsonObject {
        put("type", "stop")
        put("game", gameId)
    })

    fun toggleFavorite(gameId: JsonElement) = sendJson(buildJsonObject {
        put("type", "favorite")
        put("game", gameId)
    })

    fun setCheatValue(cheatIndex: Int, value: Double) {
        val sheet = _state.value.trainer?.sheet ?: return
        // Optimistic local update for ultra-responsive feel
        _state.update { st ->
            if (st.valuesSheet == sheet && cheatIndex in st.values.indices) {
                val updated = st.values.toMutableList()
                updated[cheatIndex] = value
                st.copy(values = updated)
            } else st
        }
        sendJson(buildJsonObject {
            put("type", "set")
            put("sheet", sheet)
            put("cheat", cheatIndex)
            if (value == value.toLong().toDouble()) {
                put("value", value.toLong())
            } else {
                put("value", value)
            }
        })
    }

    fun pressCheat(cheatIndex: Int) {
        val sheet = _state.value.trainer?.sheet ?: return
        sendJson(buildJsonObject {
            put("type", "press")
            put("sheet", sheet)
            put("cheat", cheatIndex)
        })
    }

    fun togglePin(cheatIndex: Int) {
        val sheet = _state.value.trainer?.sheet ?: return
        sendJson(buildJsonObject {
            put("type", "pin")
            put("sheet", sheet)
            put("cheat", cheatIndex)
        })
    }

    fun resetSheet() {
        val sheet = _state.value.trainer?.sheet ?: return
        sendJson(buildJsonObject {
            put("type", "reset")
            put("sheet", sheet)
        })
    }

    fun applyCollection(index: Int) {
        val sheet = _state.value.trainer?.sheet ?: return
        sendJson(buildJsonObject {
            put("type", "apply")
            put("sheet", sheet)
            put("collection", index)
        })
    }

    fun forgetCollection(index: Int) {
        val sheet = _state.value.trainer?.sheet ?: return
        sendJson(buildJsonObject {
            put("type", "forget")
            put("sheet", sheet)
            put("collection", index)
        })
    }

    fun saveCollection(name: String) {
        val sheet = _state.value.trainer?.sheet ?: return
        val clean = name.trim()
        if (clean.isEmpty()) return
        sendJson(buildJsonObject {
            put("type", "collect")
            put("sheet", sheet)
            put("name", clean)
        })
    }

    private fun normalizeHost(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore("#")
        return if (cleaned.contains(":")) cleaned else "$cleaned:8742"
    }
}
