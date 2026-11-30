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

    fun normalizeUserKey(nick: String): String =
        nick.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")

    fun savedNick(): String? = bridge.loadPref("account_nick")?.takeIf { it.isNotBlank() }
    fun savedHash(): String? = bridge.loadPref("account_hash")?.takeIf { it.isNotBlank() }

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
        if (cleanNick.length < 3 || key.length < 3) {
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
                IllegalStateException("Nelze se spojit se serverem nebo větev lode_pm ještě není povolená ve Firebase pravidlech.")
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
                ?: return Result.failure(IllegalStateException("Zápis účtu do Firebase se nezdařil."))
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

        // Dvoukrokove smazani uctu pres confirmDelete
        val confirmBody = buildJsonObject {
            put("confirmDelete", true)
            put("passwordHash", hash)
        }.toString()

        bridge.httpPatch(accountUrl, confirmBody)
            ?: return Result.failure(IllegalStateException("Potvrzení smazání účtu selhalo."))

        val deleted = bridge.httpDelete(accountUrl)
        if (!deleted) {
            return Result.failure(IllegalStateException("Smazání účtu na serveru selhalo."))
        }

        listOf("novacek", "lovec", "admiral", "online").forEach { cat ->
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
        val nick = savedNick() ?: return
        val key = normalizeUserKey(nick)
        if (key.isBlank()) return
        val url = "$FIREBASE_BASE_URL/leaderboards/$category/$key.json"
        val currentRaw = bridge.httpGet(url)
        val current = if (currentRaw != null && currentRaw.trim() != "null" && currentRaw.isNotBlank()) {
            try {
                json.decodeFromString<LeaderboardEntry>(currentRaw)
            } catch (_: Throwable) {
                LeaderboardEntry(nick = nick, category = category)
            }
        } else {
            LeaderboardEntry(nick = nick, category = category)
        }

        val nextBest = if (won && shotsFiredByPlayer in 1 until current.bestShots) {
            shotsFiredByPlayer
        } else {
            current.bestShots
        }

        val updated = current.copy(
            nick = nick,
            category = category,
            wins = current.wins + if (won) 1 else 0,
            losses = current.losses + if (won) 0 else 1,
            bestShots = nextBest,
            updatedAt = bridge.currentTimeMillis()
        )
        bridge.httpPut(url, json.encodeToString(updated))
    }

    suspend fun fetchLeaderboard(category: String): List<LeaderboardEntry> {
        val raw = bridge.httpGet("$FIREBASE_BASE_URL/leaderboards/$category.json") ?: return emptyList()
        if (raw.trim() == "null" || raw.isBlank()) return emptyList()
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
            val list = mutableListOf<LeaderboardEntry>()
            for ((_, elem) in obj) {
                try {
                    list.add(json.decodeFromJsonElement<LeaderboardEntry>(elem))
                } catch (_: Throwable) {
                }
            }
            list.sortedWith(
                compareByDescending<LeaderboardEntry> { it.wins }
                    .thenBy { it.losses }
                    .thenBy { it.bestShots }
            )
        } catch (_: Throwable) {
            emptyList()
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
                    if (fresh && (t.status == "waiting" || isMine)) {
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
            ?: return Result.failure(IllegalStateException("Vytvoření stolu selhalo."))
        if (saved.isBlank()) return Result.failure(IllegalStateException("Prázdná odpověď serveru."))
        return Result.success(table)
    }

    suspend fun joinTable(tableId: String, guestFleet: List<PlacedShip>): Result<OnlineTable> {
        val nick = savedNick() ?: return Result.failure(IllegalStateException("Pro vstup ke stolu se nejprve přihlas."))
        val key = normalizeUserKey(nick)
        val current = fetchTable(tableId)
            ?: return Result.failure(IllegalStateException("Stůl již neexistuje."))
        if (current.hostKey != key && current.guestKey.isNotBlank() && current.guestKey != key) {
            return Result.failure(IllegalStateException("Stůl už obsadil jiný protihráč."))
        }
        val updated = if (current.hostKey == key) {
            current
        } else {
            current.copy(
                guestKey = key,
                guestNick = nick,
                guestFleet = BattleshipEngine.encodeFleet(guestFleet),
                status = "dice",
                lastEvent = "$nick se připojil! Hoďte kostkou o první výstřel.",
                updatedAt = bridge.currentTimeMillis()
            )
        }
        bridge.httpPut("$FIREBASE_BASE_URL/tables/$tableId.json", json.encodeToString(updated))
            ?: return Result.failure(IllegalStateException("Připojení ke stolu selhalo."))
        return Result.success(updated)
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
        val current = fetchTable(tableId) ?: return null
        if (current.status != "dice") return current

        var hDice = if (isHost) rolledValue else current.hostDice
        var gDice = if (!isHost) rolledValue else current.guestDice
        var round = current.diceRound
        var nextStatus = "dice"
        var turn = ""
        var event = if (isHost) {
            "${current.hostNick} hodil $rolledValue."
        } else {
            "${current.guestNick} hodil $rolledValue."
        }

        if (hDice > 0 && gDice > 0) {
            if (hDice == gDice) {
                event = "Shoda na kostkách ($hDice : $gDice)! Hází se znovu."
                hDice = 0
                gDice = 0
                round += 1
            } else if (hDice > gDice) {
                nextStatus = "battle"
                turn = "host"
                event = "Kostky $hDice : $gDice — začíná ${current.hostNick}!"
            } else {
                nextStatus = "battle"
                turn = "guest"
                event = "Kostky $hDice : $gDice — začíná ${current.guestNick}!"
            }
        }

        val updated = current.copy(
            hostDice = hDice,
            guestDice = gDice,
            diceRound = round,
            status = nextStatus,
            currentTurn = turn,
            lastEvent = event,
            updatedAt = bridge.currentTimeMillis()
        )
        bridge.httpPut("$FIREBASE_BASE_URL/tables/$tableId.json", json.encodeToString(updated))
        return updated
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

        val updated = current.copy(
            marksOnGuest = if (isHost) encodedMarks else current.marksOnGuest,
            marksOnHost = if (!isHost) encodedMarks else current.marksOnHost,
            currentTurn = if (res.outcome == ShotOutcome.WIN) "" else nextTurn,
            status = if (res.outcome == ShotOutcome.WIN) "finished" else "battle",
            winnerKey = if (res.outcome == ShotOutcome.WIN) (if (isHost) current.hostKey else current.guestKey) else "",
            winnerNick = if (res.outcome == ShotOutcome.WIN) shooterNick else "",
            lastEvent = eventMsg,
            updatedAt = bridge.currentTimeMillis()
        )
        bridge.httpPut("$FIREBASE_BASE_URL/tables/$tableId.json", json.encodeToString(updated))
        return updated
    }

    suspend fun removeTable(tableId: String) {
        bridge.httpDelete("$FIREBASE_BASE_URL/tables/$tableId.json")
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
