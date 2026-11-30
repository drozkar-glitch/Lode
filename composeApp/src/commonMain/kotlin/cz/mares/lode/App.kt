package cz.mares.lode

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private sealed interface AppScreen {
    data object Home : AppScreen
    data class PlacementForBot(val difficulty: BotDifficulty) : AppScreen
    data class BotBattle(val difficulty: BotDifficulty, val fleet: List<PlacedShip>) : AppScreen
    data object OnlineLobby : AppScreen
    data class PlacementForOnline(val joiningTable: OnlineTable?) : AppScreen
    data class OnlineBattle(val table: OnlineTable, val fleet: List<PlacedShip>) : AppScreen
    data object Leaderboard : AppScreen
}

@Composable
fun App() {
    val platformBridge = rememberPlatformBridge()
    val credentialBridge = rememberCredentialBridge()
    val feedback = rememberFeedbackController(platformBridge)
    val firebase = remember(platformBridge) { FirebaseService(platformBridge) }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    var selectedBot by remember { mutableStateOf(BotDifficulty.LOVEC) }
    var currentNick by remember { mutableStateOf(firebase.savedNick()) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var globalError by remember { mutableStateOf<String?>(null) }

    LodeTheme {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            when (val s = screen) {
                is AppScreen.Home -> {
                    HomeScreen(
                        selectedDifficulty = selectedBot,
                        onSelectDifficulty = {
                            feedback.onTap()
                            selectedBot = it
                        },
                        currentNick = currentNick,
                        feedback = feedback,
                        onOpenAuth = {
                            feedback.onTap()
                            showAuthDialog = true
                        },
                        onOpenRules = {
                            feedback.onTap()
                            showRulesDialog = true
                        },
                        onStartBot = {
                            feedback.onTap()
                            screen = AppScreen.PlacementForBot(selectedBot)
                        },
                        onOpenOnline = {
                            feedback.onTap()
                            screen = AppScreen.OnlineLobby
                        },
                        onOpenLeaderboard = {
                            feedback.onTap()
                            screen = AppScreen.Leaderboard
                        }
                    )
                }

                is AppScreen.PlacementForBot -> {
                    PlacementScreen(
                        modeSubtitle = "Offline proti botovi: ${s.difficulty.title}",
                        feedback = feedback,
                        onBack = { screen = AppScreen.Home },
                        onFleetLocked = { lockedFleet ->
                            screen = AppScreen.BotBattle(s.difficulty, lockedFleet)
                        }
                    )
                }

                is AppScreen.BotBattle -> {
                    BotBattleScreen(
                        difficulty = s.difficulty,
                        playerFleet = s.fleet,
                        firebase = firebase,
                        feedback = feedback,
                        onExit = { screen = AppScreen.Home },
                        onPlayAgain = { screen = AppScreen.PlacementForBot(s.difficulty) }
                    )
                }

                is AppScreen.OnlineLobby -> {
                    OnlineLobbyScreen(
                        firebase = firebase,
                        currentNick = currentNick,
                        onBack = { screen = AppScreen.Home },
                        onRequireAuth = { showAuthDialog = true },
                        onCreateTableRequest = {
                            screen = AppScreen.PlacementForOnline(joiningTable = null)
                        },
                        onJoinTableRequest = { tableToJoin ->
                            val myKey = currentNick?.let { firebase.normalizeUserKey(it) } ?: ""
                            if (myKey.isNotBlank() && tableToJoin.hostKey == myKey) {
                                val restoredFleet = BattleshipEngine.decodeFleet(tableToJoin.hostFleet)
                                screen = AppScreen.OnlineBattle(tableToJoin, restoredFleet)
                            } else if (myKey.isNotBlank() && tableToJoin.guestKey == myKey) {
                                val restoredFleet = BattleshipEngine.decodeFleet(tableToJoin.guestFleet)
                                screen = AppScreen.OnlineBattle(tableToJoin, restoredFleet)
                            } else {
                                screen = AppScreen.PlacementForOnline(joiningTable = tableToJoin)
                            }
                        }
                    )
                }

                is AppScreen.PlacementForOnline -> {
                    PlacementScreen(
                        modeSubtitle = if (s.joiningTable == null) {
                            "Založení online stolu 1v1"
                        } else {
                            "Připojení ke stolu: ${s.joiningTable.hostNick}"
                        },
                        feedback = feedback,
                        onBack = { screen = AppScreen.OnlineLobby },
                        onFleetLocked = { lockedFleet ->
                            scope.launch {
                                val result = if (s.joiningTable == null) {
                                    firebase.createTable(lockedFleet)
                                } else {
                                    firebase.joinTable(s.joiningTable.id, lockedFleet)
                                }
                                result.onSuccess { tbl ->
                                    screen = AppScreen.OnlineBattle(tbl, lockedFleet)
                                }.onFailure { err ->
                                    globalError = err.message ?: "Spojení se stolem selhalo."
                                }
                            }
                        }
                    )
                }

                is AppScreen.OnlineBattle -> {
                    OnlineBattleScreen(
                        initialTable = s.table,
                        myFleet = s.fleet,
                        firebase = firebase,
                        feedback = feedback,
                        onExit = { screen = AppScreen.OnlineLobby }
                    )
                }

                is AppScreen.Leaderboard -> {
                    LeaderboardScreen(
                        firebase = firebase,
                        onBack = { screen = AppScreen.Home }
                    )
                }
            }

            if (showAuthDialog) {
                AccountAuthDialog(
                    firebase = firebase,
                    credentialBridge = credentialBridge,
                    currentNick = currentNick,
                    onDismiss = { showAuthDialog = false },
                    onAccountChanged = { updatedNick -> currentNick = updatedNick }
                )
            }

            if (showRulesDialog) {
                RulesDialog(onDismiss = { showRulesDialog = false })
            }

            if (globalError != null) {
                AlertDialog(
                    onDismissRequest = { globalError = null },
                    title = { Text("Upozornění") },
                    text = { Text(globalError ?: "") },
                    confirmButton = {
                        Button(onClick = { globalError = null }) {
                            Text("OK")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    selectedDifficulty: BotDifficulty,
    onSelectDifficulty: (BotDifficulty) -> Unit,
    currentNick: String?,
    feedback: FeedbackController,
    onOpenAuth: () -> Unit,
    onOpenRules: () -> Unit,
    onStartBot: () -> Unit,
    onOpenOnline: () -> Unit,
    onOpenLeaderboard: () -> Unit
) {
    val palette = LocalPaperPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenRules,
                    modifier = Modifier.heightIn(min = 40.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("📖 Pravidla", maxLines = 1, softWrap = false)
                }
                SoundToggleButton(feedback = feedback)
            }

            OutlinedButton(
                onClick = onOpenAuth,
                modifier = Modifier.heightIn(min = 40.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (currentNick != null) "👤 $currentNick" else "👤 Přihlášení",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Lodě PM",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Klasická námořní bitva na čtverečkovaném papíru 10×10",
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShipSilhouetteMini(ShipKind.CRUISER_T, 0, 13.dp, palette.penBlue)
                    ShipSilhouetteMini(ShipKind.DESTROYER_3, 0, 13.dp, palette.penBlue)
                    ShipSilhouetteMini(ShipKind.FRIGATE_2, 0, 13.dp, palette.penBlue)
                    ShipSilhouetteMini(ShipKind.SUBMARINE_1, 0, 13.dp, palette.penBlue)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1× Křižník T (4) • 2× Křižník (3) • 3× Torpédoborec (2) • 4× Ponorka (1)",
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Hra proti botovi (offline ihned)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                BotDifficulty.entries.forEach { diff ->
                    val selected = diff == selectedDifficulty
                    Surface(
                        onClick = { onSelectDifficulty(diff) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(diff.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    text = diff.subtitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectDifficulty(diff) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onStartBot,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "⚓ Rozmístit lodě a hrát (${selectedDifficulty.title})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenOnline,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("🌐 Online stoly 1v1", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenLeaderboard,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("🏆 Žebříčky", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "© 2026 Created by Pavel Mareš",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RulesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pravidla papírových Lodí", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("• Hrací plocha: čtverečkovaný papír 10×10 (sloupce A až J, řádky 1 až 10).", fontSize = 13.sp)
                Text("• Flotila 10 lodí (20 políček): 1× Křižník ve tvaru T (4 pole), 2× třímístná loď, 3× dvoumístná loď a 4× jednomístná ponorka.", fontSize = 13.sp)
                Text("• Zákaz dotyku: lodě se nesmí vzájemně dotýkat stranou ani rohem.", fontSize = 13.sp)
                Text("• Start partie: o prvním výstřelu rozhoduje hod kostkou (při shodě se hází znovu).", fontSize = 13.sp)
                Text("• Střelba: při zásahu střílíš znovu! Po potopení celé lodi se automaticky vyšrafuje její okolí.", fontSize = 13.sp)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Rozumím")
            }
        }
    )
}
