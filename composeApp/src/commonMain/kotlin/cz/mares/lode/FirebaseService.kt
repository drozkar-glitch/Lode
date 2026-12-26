package cz.mares.lode

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlin.random.Random

private const val FIREBASE_BASE_URL =
    "https://mares-games-default-rtdb.europe-west1.firebasedatabase.app/lode_pm"

private val BLOCKED_NICK_ROOTS = listOf(
    "admin", "moderator", "system", "support",
    "kurv", "kokot", "pica", "pico", "curak", "hovn", "fuck", "shit", "nazi", "hitler"
)

@Serializable
data class PlayerAccount(
    val nick: String = "",
    val passwordHash: String = "",
    val confirmDelete: Boolean = false,
    val createdAt: Long = 0L
)

@Serializable
data class LeaderboardEntry(
    val nick: String = "",
    val category: String = "",
    val wins: Int = 0,
    val losses: Int = 0,
    val bestShots: Int = 999,
    val updatedAt: Long = 0L
)

data class LeaderboardFetchResult(
    val entries: List<LeaderboardEntry>,
    val isOffline: Boolean
)

@Serializable
data class OnlineTable(
    val id: String = "",
    val title: String = "",
    val hostKey: String = "",
    val hostNick: String = "",
    val guestKey: String = "",
    val guestNick: String = "",
    val hostFleet: String = "",
    val guestFleet: String = "",
    val marksOnHost: String = "",
    val marksOnGuest: String = "",
    val hostDice: Int = 0,
    val guestDice: Int = 0,
    val diceRound: Int = 1,
    val currentTurn: String = "",
    val status: String = "waiting",
    val lastEvent: String = "",
    val winnerKey: String = "",
    val winnerNick: String = "",
    val updatedAt: Long = 0L
)

class FirebaseService(private val bridge: PlatformBridge) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val allCategories = listOf("novacek", "lovec", "admiral", "online")

    fun normalizeUserKey(nick: String): String =
        nick.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")

    fun validateNickname(rawInput: String): String? {
        val clean = rawInput.trim()
        if (clean.length < 3) {
            return "Přezdívka musí mít alespoň 3 znaky."
        }
        if (clean.length > 18) {
            return "Přezdívka může mít maximálně 18 znaků."
        }
        if (clean.any { it.isISOControl() }) {
            return "Přezdívka obsahuje nepovolené řídicí znaky."
        }
        val alnumCount = clean.count { it.isLetterOrDigit() }
        if (alnumCount < 2) {
            return "Přezdívka musí obsahovat alespoň 2 písmena nebo číslice."
        }
        val lowerAscii = clean.lowercase()
            .replace('á', 'a').replace('č', 'c').replace('ď', 'd')
            .replace('é', 'e').replace('ě', 'e').replace('í', 'i')
            .replace('ň', 'n').replace('ó', 'o').replace('ř', 'r')
            .replace('š', 's').replace('ť', 't').replace('ú', 'u')
            .replace('ů', 'u').replace('ý', 'y').replace('ž', 'z')
        if (BLOCKED_NICK_ROOTS.any { lowerAscii.contains(it) }) {
            return "Zvol prosím slušnou herní přezdívku (bez nevhodných či systémových slov)."
        }
        return null
    }

    fun savedNick(): String? = bridge.loadPref("account_nick")?.takeIf { it.isNotBlank() }
    fun savedHash(): String? = bridge.loadPref("account_hash")?.takeIf { it.isNotBlank() }

    fun loadThemeMode(): ThemeMode = ThemeMode.fromKey(bridge.loadPref("theme_mode"))

    fun saveThemeMode(mode: ThemeMode) {
        bridge.savePref("theme_mode", mode.key)
    }

    fun loadLocalStats(category: String): LocalCategoryStats {
        val raw = bridge.loadPref("local_stats_$category") ?: return LocalCategoryStats()
        return try {
            json.decodeFromString<LocalCategoryStats>(raw)
        } catch (_: Throwable) {
            LocalCategoryStats()
        }
    }

    private fun saveLocalStats(category: String, stats: LocalCategoryStats) {
        try {
            bridge.savePref("local_stats_$category", json.encodeToString(stats))
        } catch (_: Throwable) {
        }
    }

    fun loadTotalLocalSummary(): Pair<Int, Int?> {
        var totalWins = 0
        var bestOverall = 999
        for (cat in allCategories) {
            val st = loadLocalStats(cat)
            totalWins += st.wins
            if (st.bestShots in 1 until bestOverall) {
                bestOverall = st.bestShots
            }
        }
        return totalWins to (bestOverall.takeIf { it in 1..100 })
    }

    fun isTableResultRecorded(tableId: String): Boolean =
        tableId.isNotBlank() && bridge.loadPref("recorded_tbl_$tableId") == "1"

    fun markTableResultRecorded(tableId: String) {
        if (tableId.isNotBlank()) {
            bridge.savePref("recorded_tbl_$tableId", "1")
        }
    }

    fun logoutLocal() {
        bridge.removePref("account_nick")
        bridge.removePref("account_hash")
    }

    suspend fun registerOrLogin(
        nickInput: String,
        secretInput: String,
        createNew: Boolean
    ): Result<PlayerAccount> {
        val cleanNick = nickInput.trim()
        val key = normalizeUserKey(cleanNick)

        if (createNew) {
            val nickError = validateNickname(cleanNick)
            if (nickError != null) {
                return Result.failure(IllegalArgumentException(nickError))
            }
        } else if (cleanNick.length < 3 || key.length < 3) {
            return Result.failure(IllegalArgumentException("Přezdívka musí mít alespoň 3 znaky."))
        }

        if (secretInput.trim().length < 4) {
            return Result.failure(IllegalArgumentException("Heslo nebo PIN musí mít alespoň 4 znaky."))
        }

        val hash = sha256Hex("lode_pm:$key:${secretInput.trim()}")
        val url = "$FIREBASE_BASE_URL/accounts/$key.json"
        val existingRaw = bridge.httpGet(url)

        if (existingRaw == null) {
            return Result.failure(
                IllegalStateException("Nelze se spojit se serverem. Zkontroluj připojení k internetu — offline proti botovi můžeš hrát ihned bez přihlášení.")
            )
        }

        if (existingRaw.trim() == "null" || existingRaw.isBlank()) {
            if (!createNew) {
                return Result.failure(IllegalArgumentException("Účet s touto přezdívkou neexistuje."))
            }
            val account = PlayerAccount(
                nick = cleanNick,
                passwordHash = hash,
                confirmDelete = false,
                createdAt = bridge.currentTimeMillis()
            )
            val saved = bridge.httpPut(url, json.encodeToString(account))
                ?: return Result.failure(IllegalStateException("Zápis účtu na server se nezdařil."))
            if (saved.isBlank()) {
                return Result.failure(IllegalStateException("Prázdná odpověď serveru."))
            }
            bridge.savePref("account_nick", account.nick)
            bridge.savePref("account_hash", account.passwordHash)
            return Result.success(account)
        } else {
            if (createNew) {
                return Result.failure(IllegalArgumentException("Tato přezdívka je již obsazená. Zvol přihlášení."))
            }
            val existing = try {
                json.decodeFromString<PlayerAccount>(existingRaw)
            } catch (_: Throwable) {
                return Result.failure(IllegalStateException("Poškozená data účtu."))
            }
            if (existing.passwordHash != hash) {
                return Result.failure(IllegalArgumentException("Nesprávné heslo nebo PIN."))
            }
            bridge.savePref("account_nick", existing.nick)
            bridge.savePref("account_hash", existing.passwordHash)
            return Result.success(existing)
        }
    }

    suspend fun deleteCurrentAccount(): Result<Unit> {
        val nick = savedNick() ?: return Result.failure(IllegalStateException("Nejsi přihlášen."))
        val hash = savedHash() ?: return Result.failure(IllegalStateException("Chybí ověření účtu."))
        val key = normalizeUserKey(nick)
        val accountUrl = "$FIREBASE_BASE_URL/accounts/$key.json"

        // 1. Uklid otevrenych nebo rozehranych online stolu hrace (GDPR pravo na vymaz)
        try {
            val myTables = fetchOpenAndMyTables().filter { it.hostKey == key || it.guestKey == key }
            for (tbl in myTables) {
                if (tbl.hostKey == key && (tbl.status == "waiting" || tbl.status == "finished")) {
                    removeTable(tbl.id)
                } else if (tbl.status == "dice" || tbl.status == "battle") {
                    forfeitOrCloseTable(tbl, isHost = (tbl.hostKey == key))
                }
            }
        } catch (_: Throwable) {
        }

        // 2. Dvoukrokove smazani uctu pres confirmDelete
        val confirmBody = buildJsonObject {
            put("confirmDelete", true)
            put("passwordHash", hash)
        }.toString()

        bridge.httpPatch(accountUrl, confirmBody)
            ?: return Result.failure(IllegalStateException("Potvrzení smazání účtu selhalo (zkontroluj internet)."))

        val deleted = bridge.httpDelete(accountUrl)
        if (!deleted) {
            return Result.failure(IllegalStateException("Smazání účtu na serveru selhalo."))
        }

        // 3. Smazani vsech zaznamu hrace z online zebricku
        allCategories.forEach { cat ->
            bridge.httpDelete("$FIREBASE_BASE_URL/leaderboards/$cat/$key.json")
        }

        logoutLocal()
        return Result.success(Unit)
    }

    suspend fun recordGameResult(
        category: String,
        won: Boolean,
        shotsFiredByPlayer: Int
    ) {
        // 1. Vzdy nejprve ulozit lokalne do zarizeni (funguje 100% offline i bez uctu)
        val localCur = loadLocalStats(category)
        val localBest = if (won && shotsFiredByPlayer in 1 until localCur.bestShots) {
            shotsFiredByPlayer
        } else {
            localCur.bestShots
        }
        val updatedLocal = localCur.copy(
            wins = localCur.wins + if (won) 1 else 0,
            losses = localCur.losses + if (won) 0 else 1,
            bestShots = localBest
        )
        saveLocalStats(category, updatedLocal)

        // 2. Pokud je hrac prihlasen, tise synchronizovat do Firebase na pozadi
        val nick = savedNick() ?: return
        val key = normalizeUserKey(nick)
        if (key.isBlank()) return
        try {
            val url = "$FIREBASE_BASE_URL/leaderboards/$category/$key.json"
            val currentRaw = bridge.httpGet(url) ?: return
            val current = if (currentRaw.trim() != "null" && currentRaw.isNotBlank()) {
                try {
                    json.decodeFromString<LeaderboardEntry>(currentRaw)
                } catch (_: Throwable) {
                    LeaderboardEntry(nick = nick, category = category)
                }
            } else {
                LeaderboardEntry(nick = nick, category = category)
            }

            val candidateBest = minOf(
                if (won && shotsFiredByPlayer >= 1) shotsFiredByPlayer else 999,
                current.bestShots
            )

            val updated = current.copy(
                nick = nick,
                category = category,
                wins = current.wins + if (won) 1 else 0,
                losses = current.losses + if (won) 0 else 1,
                bestShots = candidateBest,
                updatedAt = bridge.currentTimeMillis()
            )
            bridge.httpPut(url, json.encodeToString(updated))
        } catch (_: Throwable) {
        }
    }

    suspend fun fetchLeaderboardWithStatus(category: String): LeaderboardFetchResult {
        val raw = bridge.httpGet("$FIREBASE_BASE_URL/leaderboards/$category.json")
            ?: return LeaderboardFetchResult(entries = emptyList(), isOffline = true)
        if (raw.trim() == "null" || raw.isBlank()) {
            return LeaderboardFetchResult(entries = emptyList(), isOffline = false)
        }
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject
                ?: return LeaderboardFetchResult(entries = emptyList(), isOffline = false)
            val list = mutableListOf<LeaderboardEntry>()
            for ((_, elem) in obj) {
                try {
                    list.add(json.decodeFromJsonElement<LeaderboardEntry>(elem))
                } catch (_: Throwable) {
                }
            }
            val top50 = list.sortedWith(
                compareByDescending<LeaderboardEntry> { it.wins }
                    .thenBy { it.losses }
                    .thenBy { it.bestShots }
            ).take(50)
            LeaderboardFetchResult(entries = top50, isOffline = false)
        } catch (_: Throwable) {
            LeaderboardFetchResult(entries = emptyList(), isOffline = false)
        }
    }

    suspend fun fetchOpenAndMyTables(): List<OnlineTable> {
        val raw = bridge.httpGet("$FIREBASE_BASE_URL/tables.json") ?: return emptyList()
        if (raw.trim() == "null" || raw.isBlank()) return emptyList()
        val now = bridge.currentTimeMillis()
        val myKey = savedNick()?.let { normalizeUserKey(it) } ?: ""
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
            val list = mutableListOf<OnlineTable>()
            for ((_, elem) in obj) {
                try {
                    val t = json.decodeFromJsonElement<OnlineTable>(elem)
                    val fresh = (now - t.updatedAt) < 3_600_000L
                    val isMine = myKey.isNotBlank() && (t.hostKey == myKey || t.guestKey == myKey)
                    if (fresh && (t.status == "waiting" || (isMine && t.status != "finished"))) {
                        list.add(t)
                    }
                } catch (_: Throwable) {
                }
            }
            list.sortedByDescending { it.updatedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun createTable(fleet: List<PlacedShip>): Result<OnlineTable> {
        val nick = savedNick() ?: return Result.failure(IllegalStateException("Pro hru 1v1 se nejprve přihlas."))
        val key = normalizeUserKey(nick)
        val tableId = "tbl_${bridge.currentTimeMillis()}_${Random.nextInt(100, 999)}"
        val emptyMarks = BattleshipEngine.encodeMarks(BattleshipEngine.emptyMarks())
        val table = OnlineTable(
            id = tableId,
            title = "Stůl hráče $nick",
            hostKey = key,
            hostNick = nick,
            hostFleet = BattleshipEngine.encodeFleet(fleet),
            marksOnHost = emptyMarks,
            marksOnGuest = emptyMarks,
            status = "waiting",
            lastEvent = "Čekání na soupeře...",
            updatedAt = bridge.currentTimeMillis()
        )
        val saved = bridge.httpPut("$FIREBASE_BASE_URL/tables/$tableId.json", json.encodeToString(table))
            ?: return Result.failure(IllegalStateException("Vytvoření stolu selhalo (zkontroluj internet)."))
        if (saved.isBlank()) return Result.failure(IllegalStateException("Prázdná odpověď serveru."))
        return Result.success(table)
    }

    suspend fun joinTable(tableId: String, guestFleet: List<PlacedShip>): Result<OnlineTable> {
        val nick = savedNick() ?: return Result.failure(IllegalStateException("Pro vstup ke stolu se nejprve přihlas."))
        val key = normalizeUserKey(nick)
        val current = fetchTable(tableId)
            ?: return Result.failure(IllegalStateException("Stůl již neexistuje."))
        if (current.hostKey != key && current.guestKey.isNotBlank() && current.guestKey != key) {
            return Result.failure(IllegalStateException("Stůl už mezitím obsadil jiný protihráč."))
        }
        if (current.hostKey == key) {
            return Result.success(current)
        }
        val now = bridge.currentTimeMillis()
        val encodedGuestFleet = BattleshipEngine.encodeFleet(guestFleet)
        val joinEvent = "$nick se připojil! Hoďte kostkou o první výstřel."
        val patchJson = buildJsonObject {
            put("guestKey", key)
            put("guestNick", nick)
            put("guestFleet", encodedGuestFleet)
            put("status", "dice")
            put("lastEvent", joinEvent)
            put("updatedAt", now)
        }.toString()

        bridge.httpPatch("$FIREBASE_BASE_URL/tables/$tableId.json", patchJson)
            ?: return Result.failure(IllegalStateException("Připojení ke stolu selhalo."))

        return Result.success(
            current.copy(
                guestKey = key,
                guestNick = nick,
                guestFleet = encodedGuestFleet,
                status = "dice",
                lastEvent = joinEvent,
                updatedAt = now
            )
        )
    }

    suspend fun fetchTable(tableId: String): OnlineTable? {
        val raw = bridge.httpGet("$FIREBASE_BASE_URL/tables/$tableId.json") ?: return null
        if (raw.trim() == "null" || raw.isBlank()) return null
        return try {
            json.decodeFromString<OnlineTable>(raw)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun submitOnlineDiceRoll(tableId: String, isHost: Boolean, rolledValue: Int): OnlineTable? {
        val url = "$FIREBASE_BASE_URL/tables/$tableId.json"
        val now = bridge.currentTimeMillis()

        // 1. Atomicky PATCH pouze vlastni kostky (nikdy neprepise soucasny hod soupere!)
        val myField = if (isHost) "hostDice" else "guestDice"
        val partialPatch = buildJsonObject {
            put(myField, rolledValue)
            put("updatedAt", now)
        }.toString()
        bridge.httpPatch(url, partialPatch) ?: return null

        // 2. Nacteme aktualni stav obou kostek po atomickem zapisu
        val afterRoll = fetchTable(tableId) ?: return null
        if (afterRoll.status != "dice") return afterRoll

        val hDice = afterRoll.hostDice
        val gDice = afterRoll.guestDice

        if (hDice > 0 && gDice > 0) {
            return if (hDice == gDice) {
                val tieEvent = "Shoda na kostkách ($hDice : $gDice)! Hází se znovu."
                val nextRound = afterRoll.diceRound + 1
                val tiePatch = buildJsonObject {
                    put("hostDice", 0)
                    put("guestDice", 0)
                    put("diceRound", nextRound)
                    put("lastEvent", tieEvent)
                    put("updatedAt", bridge.currentTimeMillis())
                }.toString()
                bridge.httpPatch(url, tiePatch)
                afterRoll.copy(
                    hostDice = 0,
                    guestDice = 0,
                    diceRound = nextRound,
                    lastEvent = tieEvent
                )
            } else {
                val hostWins = hDice > gDice
                val turn = if (hostWins) "host" else "guest"
                val starter = if (hostWins) afterRoll.hostNick else afterRoll.guestNick
                val winEvent = "Kostky $hDice : $gDice — začíná $starter!"
                val resolvePatch = buildJsonObject {
                    put("status", "battle")
                    put("currentTurn", turn)
                    put("lastEvent", winEvent)
                    put("updatedAt", bridge.currentTimeMillis())
                }.toString()
                bridge.httpPatch(url, resolvePatch)
                afterRoll.copy(
                    status = "battle",
                    currentTurn = turn,
                    lastEvent = winEvent
                )
            }
        } else {
            val rollerNick = if (isHost) afterRoll.hostNick else afterRoll.guestNick
            val waitEvent = "$rollerNick hodil $rolledValue — čeká se na soupeře."
            val eventPatch = buildJsonObject {
                put("lastEvent", waitEvent)
            }.toString()
            bridge.httpPatch(url, eventPatch)
            return afterRoll.copy(lastEvent = waitEvent)
        }
    }

    suspend fun fireOnlineShot(
        tableId: String,
        isHost: Boolean,
        x: Int,
        y: Int
    ): OnlineTable? {
        val current = fetchTable(tableId) ?: return null
        if (current.status != "battle") return current
        val expectedTurn = if (isHost) "host" else "guest"
        if (current.currentTurn != expectedTurn) return current

        val targetFleet = BattleshipEngine.decodeFleet(
            if (isHost) current.guestFleet else current.hostFleet
        )
        if (targetFleet.isEmpty()) return current

        val currentMarks = BattleshipEngine.decodeMarks(
            if (isHost) current.marksOnGuest else current.marksOnHost
        )

        val res = BattleshipEngine.fireShot(targetFleet, currentMarks, x, y)
        if (res.outcome == ShotOutcome.ALREADY_SHOT) return current

        val encodedMarks = BattleshipEngine.encodeMarks(res.updatedMarks)
        val shooterNick = if (isHost) current.hostNick else current.guestNick
        val coordLabel = Coord(x, y).label()

        val nextTurn = when (res.outcome) {
            ShotOutcome.MISS -> if (isHost) "guest" else "host"
            ShotOutcome.HIT, ShotOutcome.SUNK, ShotOutcome.WIN -> expectedTurn
            ShotOutcome.ALREADY_SHOT -> expectedTurn
        }

        val eventMsg = when (res.outcome) {
            ShotOutcome.MISS -> "$shooterNick: $coordLabel — Voda!"
            ShotOutcome.HIT -> "$shooterNick: $coordLabel — Zásah! Střílí znovu."
            ShotOutcome.SUNK -> "$shooterNick: $coordLabel — Potopena ${res.sunkShip?.kind?.title ?: "loď"}!"
            ShotOutcome.WIN -> "$shooterNick potopil celou flotilu a vyhrává!"
            ShotOutcome.ALREADY_SHOT -> current.lastEvent
        }

        val now = bridge.currentTimeMillis()
        val isWin = res.outcome == ShotOutcome.WIN
        val winKey = if (isWin) (if (isHost) current.hostKey else current.guestKey) else ""
        val winNick = if (isWin) shooterNick else ""
        val marksField = if (isHost) "marksOnGuest" else "marksOnHost"

        val patchBody = buildJsonObject {
            put(marksField, encodedMarks)
            put("currentTurn", if (isWin) "" else nextTurn)
            put("status", if (isWin) "finished" else "battle")
            put("winnerKey", winKey)
            put("winnerNick", winNick)
            put("lastEvent", eventMsg)
            put("updatedAt", now)
        }.toString()

        bridge.httpPatch("$FIREBASE_BASE_URL/tables/$tableId.json", patchBody) ?: return null

        return current.copy(
            marksOnGuest = if (isHost) encodedMarks else current.marksOnGuest,
            marksOnHost = if (!isHost) encodedMarks else current.marksOnHost,
            currentTurn = if (isWin) "" else nextTurn,
            status = if (isWin) "finished" else "battle",
            winnerKey = winKey,
            winnerNick = winNick,
            lastEvent = eventMsg,
            updatedAt = now
        )
    }

    suspend fun forfeitOrCloseTable(table: OnlineTable, isHost: Boolean) {
        if (table.id.isBlank()) return
        if (table.status == "waiting" || table.guestKey.isBlank()) {
            removeTable(table.id)
            return
        }
        if (table.status == "finished") return

        val leaverNick = if (isHost) table.hostNick else table.guestNick
        val winnerKey = if (isHost) table.guestKey else table.hostKey
        val winnerNick = if (isHost) table.guestNick else table.hostNick
        val now = bridge.currentTimeMillis()

        val patchBody = buildJsonObject {
            put("status", "finished")
            put("currentTurn", "")
            put("winnerKey", winnerKey)
            put("winnerNick", winnerNick)
            put("lastEvent", "$leaverNick vzdal bitvu — vítězí $winnerNick!")
            put("updatedAt", now)
        }.toString()

        bridge.httpPatch("$FIREBASE_BASE_URL/tables/${table.id}.json", patchBody)
    }

    suspend fun removeTable(tableId: String) {
        if (tableId.isNotBlank()) {
            bridge.httpDelete("$FIREBASE_BASE_URL/tables/$tableId.json")
        }
    }
}

fun sha256Hex(input: String): String {
    val bytes = input.encodeToByteArray()
    val k = intArrayOf(
        0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
        -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
        -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
        -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0x0bf1ca7b, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e
    )

    val bitLen = bytes.size.toLong() * 8L
    val padLen = ((56 - (bytes.size + 1) % 64) + 64) % 64
    val padded = ByteArray(bytes.size + 1 + padLen + 8)
    bytes.copyInto(padded, 0)
    padded[bytes.size] = 0x80.toByte()
    for (i in 0 until 8) {
        padded[padded.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xFF).toByte()
    }

    var h0 = 0x6a09e667
    var h1 = -0x4498517b
    var h2 = 0x3c6ef372
    var h3 = -0x5ab00ac6
    var h4 = 0x510e527f
    var h5 = -0x64fa9774
    var h6 = 0x1f83d9ab
    var h7 = 0x5be0cd19

    val w = IntArray(64)
    var offset = 0
    while (offset < padded.size) {
        for (i in 0 until 16) {
            val j = offset + i * 4
            w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                ((padded[j + 1].toInt() and 0xFF) shl 16) or
                ((padded[j + 2].toInt() and 0xFF) shl 8) or
                (padded[j + 3].toInt() and 0xFF)
        }
        for (i in 16 until 64) {
            val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
            val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
            w[i] = w[i - 16] + s0 + w[i - 7] + s1
        }

        var a = h0
        var b = h1
        var c = h2
        var d = h3
        var e = h4
        var f = h5
        var g = h6
        var h = h7

        for (i in 0 until 64) {
            val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val ch = (e and f) xor (e.inv() and g)
            val temp1 = h + s1 + ch + k[i] + w[i]
            val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val maj = (a and b) xor (a and c) xor (b and c)
            val temp2 = s0 + maj

            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }

        h0 += a
        h1 += b
        h2 += c
        h3 += d
        h4 += e
        h5 += f
        h6 += g
        h7 += h
        offset += 64
    }

    val digest = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
    val hexChars = "0123456789abcdef"
    return buildString(64) {
        for (word in digest) {
            for (shift in 28 downTo 0 step 4) {
                append(hexChars[(word ushr shift) and 0x0F])
            }
        }
    }
}
