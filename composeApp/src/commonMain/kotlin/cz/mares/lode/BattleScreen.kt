package cz.mares.lode

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun BotBattleScreen(
    difficulty: BotDifficulty,
    playerFleet: List<PlacedShip>,
    firebase: FirebaseService,
    onExit: () -> Unit,
    onPlayAgain: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val palette = LocalPaperPalette.current

    val botFleet = remember(difficulty) { BattleshipEngine.generateBotFleet(difficulty) }
    var marksOnBot by remember { mutableStateOf(BattleshipEngine.emptyMarks()) }
    var marksOnPlayer by remember { mutableStateOf(BattleshipEngine.emptyMarks()) }

    var phase by remember { mutableStateOf("dice") }
    var isRollingDice by remember { mutableStateOf(false) }
    var playerDice by remember { mutableStateOf(1) }
    var botDice by remember { mutableStateOf(1) }
    var diceMessage by remember { mutableStateOf("Hoď kostkou — vyšší číslo pálí první!") }

    var isPlayerTurn by remember { mutableStateOf(true) }
    var viewingEnemyPaper by remember { mutableStateOf(true) }
    var playerShotsCount by remember { mutableStateOf(0) }
    var lastEnemyShotCoord by remember { mutableStateOf<Coord?>(null) }
    var lastBotShotCoord by remember { mutableStateOf<Coord?>(null) }
    var battleBanner by remember { mutableStateOf("") }
    var playerWon by remember { mutableStateOf(false) }
    var resultSaved by remember { mutableStateOf(false) }

    LaunchedEffect(phase, isPlayerTurn) {
        if (phase == "battle" && !isPlayerTurn) {
            delay(550L)
            while (phase == "battle" && !isPlayerTurn) {
                val shot = BattleshipEngine.chooseBotShot(
                    difficulty = difficulty,
                    marksOnPlayer = marksOnPlayer,
                    playerFleetForCountOnly = playerFleet
                )
                val res = BattleshipEngine.fireShot(playerFleet, marksOnPlayer, shot.x, shot.y)
                marksOnPlayer = res.updatedMarks
                lastBotShotCoord = shot

                when (res.outcome) {
                    ShotOutcome.MISS -> {
                        battleBanner = "${difficulty.title} vystřelil na ${shot.label()} — Voda! Jsi na tahu."
                        isPlayerTurn = true
                    }
                    ShotOutcome.HIT -> {
                        battleBanner = "${difficulty.title} zasáhl tvou loď na ${shot.label()}! Střílí znovu..."
                        delay(650L)
                    }
                    ShotOutcome.SUNK -> {
                        battleBanner = "${difficulty.title} potopil tvůj ${res.sunkShip?.kind?.title ?: "člun"} (${shot.label()})! Střílí znovu..."
                        delay(700L)
                    }
                    ShotOutcome.WIN -> {
                        battleBanner = "${difficulty.title} potopil celou tvou flotilu!"
                        playerWon = false
                        phase = "finished"
                    }
                    ShotOutcome.ALREADY_SHOT -> {
                        isPlayerTurn = true
                    }
                }
            }
        }
    }

    LaunchedEffect(phase) {
        if (phase == "finished" && !resultSaved) {
            resultSaved = true
            firebase.recordGameResult(
                category = difficulty.key,
                won = playerWon,
                shotsFiredByPlayer = playerShotsCount
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onExit,
                modifier = Modifier.heightIn(min = 40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("← Ukončit", fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Soupeř: ${difficulty.title}",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (phase == "dice") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Losování prvního výstřelu",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = diceMessage,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ty", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            DiceFaceCanvas(value = playerDice, accent = MaterialTheme.colorScheme.primary)
                        }
                        Text("VS", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(difficulty.title, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            DiceFaceCanvas(value = botDice, accent = MaterialTheme.colorScheme.secondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        enabled = !isRollingDice,
                        onClick = {
                            scope.launch {
                                isRollingDice = true
                                repeat(11) {
                                    playerDice = Random.nextInt(1, 7)
                                    botDice = Random.nextInt(1, 7)
                                    delay(55L)
                                }
                                val finalP = Random.nextInt(1, 7)
                                val finalB = Random.nextInt(1, 7)
                                playerDice = finalP
                                botDice = finalB

                                if (finalP == finalB) {
                                    diceMessage = "Shoda $finalP : $finalB! Hoď kostkou znovu."
                                    isRollingDice = false
                                } else {
                                    val playerStarts = finalP > finalB
                                    diceMessage = if (playerStarts) {
                                        "Padlo $finalP : $finalB — pálíš první!"
                                    } else {
                                        "Padlo $finalP : $finalB — první pálí ${difficulty.title}!"
                                    }
                                    delay(900L)
                                    isPlayerTurn = playerStarts
                                    battleBanner = if (playerStarts) {
                                        "Jsi na tahu! Klepni na pole soupeře a vystřel."
                                    } else {
                                        "Začíná ${difficulty.title}..."
                                    }
                                    isRollingDice = false
                                    phase = "battle"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (isRollingDice) "Kostky se kutálí..." else "🎲 Hodit kostkou",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val enemyRemaining = botFleet.count { !BattleshipEngine.isShipSunk(it, marksOnBot) }
                        val myRemaining = playerFleet.count { !BattleshipEngine.isShipSunk(it, marksOnPlayer) }
                        Text(
                            text = when {
                                phase == "finished" && playerWon -> "🏆 Vítězství! ($playerShotsCount výstřelů)"
                                phase == "finished" -> "💥 Prohra — tvoje flotila šla ke dnu"
                                isPlayerTurn -> "🎯 Jsi na tahu — pal!"
                                else -> "⏳ Střílí ${difficulty.title}..."
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isPlayerTurn || playerWon) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = battleBanner,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Lodě soupeře: $enemyRemaining/10  •  Moje: $myRemaining/10",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MiniPaperRadar(ships = playerFleet, marks = marksOnPlayer, sizeDp = 72.dp)
                        Text("Můj papír", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            PaperViewSwitcher(
                viewingEnemyPaper = viewingEnemyPaper,
                enemyLabel = "🎯 Papír soupeře",
                ownLabel = "🛡️ Moje flotila",
                onSelectEnemy = { viewingEnemyPaper = true },
                onSelectOwn = { viewingEnemyPaper = false }
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (viewingEnemyPaper) {
                PaperGridBoard(
                    ships = botFleet,
                    showAllShips = (phase == "finished"),
                    marks = marksOnBot,
                    lastShotCoord = lastEnemyShotCoord,
                    onCellTap = { coord ->
                        if (phase != "battle" || !isPlayerTurn) return@PaperGridBoard
                        val res = BattleshipEngine.fireShot(botFleet, marksOnBot, coord.x, coord.y)
                        if (res.outcome == ShotOutcome.ALREADY_SHOT) {
                            battleBanner = "Na pole ${coord.label()} už jsi střílel — vyber volný čtvereček."
                            return@PaperGridBoard
                        }
                        playerShotsCount += 1
                        marksOnBot = res.updatedMarks
                        lastEnemyShotCoord = coord

                        when (res.outcome) {
                            ShotOutcome.MISS -> {
                                battleBanner = "${coord.label()} — Voda! Hraje ${difficulty.title}."
                                isPlayerTurn = false
                            }
                            ShotOutcome.HIT -> {
                                battleBanner = "${coord.label()} — Zásah! Střílíš znovu."
                            }
                            ShotOutcome.SUNK -> {
                                battleBanner = "${coord.label()} — Potopen ${res.sunkShip?.kind?.title ?: "křižník"}! Okolí vyšrafováno, střílíš znovu."
                            }
                            ShotOutcome.WIN -> {
                                battleBanner = "Zásah a potopena poslední loď! Vyhráváš na $playerShotsCount výstřelů."
                                playerWon = true
                                phase = "finished"
                            }
                            ShotOutcome.ALREADY_SHOT -> Unit
                        }
                    }
                )
            } else {
                PaperGridBoard(
                    ships = playerFleet,
                    showAllShips = true,
                    marks = marksOnPlayer,
                    lastShotCoord = lastBotShotCoord
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            FleetRemainingStrip(
                title = "Zbývající flotila soupeře:",
                fleet = botFleet,
                marks = marksOnBot,
                activeColor = palette.penBlue,
                sunkColor = palette.hitRed
            )

            if (phase == "finished") {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Hrát novou partii",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineBattleScreen(
    initialTable: OnlineTable,
    myFleet: List<PlacedShip>,
    firebase: FirebaseService,
    onExit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val palette = LocalPaperPalette.current
    val myNick = remember { firebase.savedNick() ?: "Hráč" }
    val myKey = remember { firebase.normalizeUserKey(myNick) }

    var table by remember { mutableStateOf(initialTable) }
    var viewingEnemyPaper by remember { mutableStateOf(true) }
    var isRollingDice by remember { mutableStateOf(false) }
    var dicePreview by remember { mutableStateOf(1) }
    var resultRecorded by remember { mutableStateOf(false) }
    var actionBusy by remember { mutableStateOf(false) }

    val isHost = table.hostKey == myKey

    LaunchedEffect(table.id) {
        while (true) {
            delay(2000L)
            val remote = firebase.fetchTable(table.id)
            if (remote != null) {
                table = remote
            }
        }
    }

    val enemyFleet = remember(table.hostFleet, table.guestFleet, isHost) {
        BattleshipEngine.decodeFleet(if (isHost) table.guestFleet else table.hostFleet)
    }
    val marksOnEnemy = remember(table.marksOnHost, table.marksOnGuest, isHost) {
        BattleshipEngine.decodeMarks(if (isHost) table.marksOnGuest else table.marksOnHost)
    }
    val marksOnMe = remember(table.marksOnHost, table.marksOnGuest, isHost) {
        BattleshipEngine.decodeMarks(if (isHost) table.marksOnHost else table.marksOnGuest)
    }

    LaunchedEffect(table.status, table.winnerKey) {
        if (table.status == "finished" && !resultRecorded && table.winnerKey.isNotBlank()) {
            resultRecorded = true
            val won = table.winnerKey == myKey
            val myShots = marksOnEnemy.count {
                it == CellMark.MISS || it == CellMark.HIT || it == CellMark.SUNK
            }
            firebase.recordGameResult(category = "online", won = won, shotsFiredByPlayer = myShots)
        }
    }

    val opponentNick = if (isHost) {
        table.guestNick.ifBlank { "Čeká se na soupeře..." }
    } else {
        table.hostNick
    }
    val isMyTurn = (isHost && table.currentTurn == "host") || (!isHost && table.currentTurn == "guest")
    val myRolledVal = if (isHost) table.hostDice else table.guestDice
    val oppRolledVal = if (isHost) table.guestDice else table.hostDice

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        if (table.status == "waiting" && isHost) {
                            firebase.removeTable(table.id)
                        }
                        onExit()
                    }
                },
                modifier = Modifier.heightIn(min = 40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("← Opustit", fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$myNick vs $opponentNick",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (table.status) {
            "waiting" -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Stůl založen — čeká se na protihráče...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Jakmile se druhý hráč připojí se svou flotilou, hodíte kostkou o první výstřel.",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                PaperGridBoard(ships = myFleet, showAllShips = true, marks = marksOnMe)
            }

            "dice" -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Online hod kostkou (kolo ${table.diceRound})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = table.lastEvent,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(myNick, fontWeight = FontWeight.Bold, maxLines = 1)
                                Spacer(modifier = Modifier.height(6.dp))
                                DiceFaceCanvas(
                                    value = if (myRolledVal > 0) myRolledVal else dicePreview,
                                    accent = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text("VS", fontWeight = FontWeight.ExtraBold)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(opponentNick, fontWeight = FontWeight.Bold, maxLines = 1)
                                Spacer(modifier = Modifier.height(6.dp))
                                DiceFaceCanvas(
                                    value = if (oppRolledVal > 0) oppRolledVal else 1,
                                    accent = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            enabled = myRolledVal == 0 && !isRollingDice,
                            onClick = {
                                scope.launch {
                                    isRollingDice = true
                                    repeat(10) {
                                        dicePreview = Random.nextInt(1, 7)
                                        delay(55L)
                                    }
                                    val rolled = Random.nextInt(1, 7)
                                    dicePreview = rolled
                                    val updated = firebase.submitOnlineDiceRoll(table.id, isHost, rolled)
                                    if (updated != null) table = updated
                                    isRollingDice = false
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (myRolledVal > 0) "Čeká se na hod soupeře..." else "🎲 Hodit kostkou",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            else -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    table.status == "finished" && table.winnerKey == myKey -> "🏆 Vítězství u online stolu!"
                                    table.status == "finished" -> "💥 Vítězí ${table.winnerNick}"
                                    isMyTurn -> "🎯 Jsi na tahu — vystřel!"
                                    else -> "⏳ Na tahu je $opponentNick..."
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = table.lastEvent,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        MiniPaperRadar(ships = myFleet, marks = marksOnMe, sizeDp = 70.dp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                PaperViewSwitcher(
                    viewingEnemyPaper = viewingEnemyPaper,
                    enemyLabel = "🎯 Papír soupeře",
                    ownLabel = "🛡️ Moje flotila",
                    onSelectEnemy = { viewingEnemyPaper = true },
                    onSelectOwn = { viewingEnemyPaper = false }
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (viewingEnemyPaper) {
                    PaperGridBoard(
                        ships = enemyFleet,
                        showAllShips = (table.status == "finished"),
                        marks = marksOnEnemy,
                        onCellTap = { coord ->
                            if (table.status != "battle" || !isMyTurn || actionBusy) return@PaperGridBoard
                            if (BattleshipEngine.markAt(marksOnEnemy, coord.x, coord.y) != CellMark.EMPTY) {
                                return@PaperGridBoard
                            }
                            scope.launch {
                                actionBusy = true
                                val updated = firebase.fireOnlineShot(table.id, isHost, coord.x, coord.y)
                                if (updated != null) table = updated
                                actionBusy = false
                            }
                        }
                    )
                } else {
                    PaperGridBoard(
                        ships = myFleet,
                        showAllShips = true,
                        marks = marksOnMe
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                FleetRemainingStrip(
                    title = "Zbývající lodě soupeře:",
                    fleet = enemyFleet,
                    marks = marksOnEnemy,
                    activeColor = palette.penBlue,
                    sunkColor = palette.hitRed
                )
            }
        }
    }
}

@Composable
private fun PaperViewSwitcher(
    viewingEnemyPaper: Boolean,
    enemyLabel: String,
    ownLabel: String,
    onSelectEnemy: () -> Unit,
    onSelectOwn: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (viewingEnemyPaper) {
            Button(
                onClick = onSelectEnemy,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = enemyLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            OutlinedButton(
                onClick = onSelectEnemy,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = enemyLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (!viewingEnemyPaper) {
            Button(
                onClick = onSelectOwn,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = ownLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            OutlinedButton(
                onClick = onSelectOwn,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = ownLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun FleetRemainingStrip(
    title: String,
    fleet: List<PlacedShip>,
    marks: List<CellMark>,
    activeColor: Color,
    sunkColor: Color
) {
    if (fleet.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                fleet.sortedByDescending { it.kind.cellCount }.forEach { ship ->
                    val sunk = BattleshipEngine.isShipSunk(ship, marks)
                    ShipSilhouetteMini(
                        kind = ship.kind,
                        rotation = 0,
                        cellDp = 7.5.dp,
                        tint = if (sunk) sunkColor.copy(alpha = 0.38f) else activeColor
                    )
                }
            }
        }
    }
}
