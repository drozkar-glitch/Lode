package cz.mares.lode

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AccountAuthDialog(
    firebase: FirebaseService,
    credentialBridge: CredentialBridge,
    currentNick: String?,
    onDismiss: () -> Unit,
    onAccountChanged: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var nick by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var isRegisterMode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAsk by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                text = if (currentNick != null) "Hráčský účet ($currentNick)" else if (isRegisterMode) "Nová registrace" else "Přihlášení hráče",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (currentNick != null) {
                    Text(
                        text = "Jsi přihlášen jako $currentNick. Tvoje výsledky se ukládají do žebříčku a můžeš zakládat online stoly 1v1.",
                        fontSize = 14.sp
                    )
                    if (errorMsg != null) {
                        Text(text = errorMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    if (!confirmDeleteAsk) {
                        OutlinedButton(
                            onClick = { confirmDeleteAsk = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("🗑️ Smazat účet a záznamy", maxLines = 1, softWrap = false)
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Opravdu trvale smazat účet $currentNick včetně výsledků v žebříčku?",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = !busy,
                                        onClick = {
                                            scope.launch {
                                                busy = true
                                                errorMsg = null
                                                val res = firebase.deleteCurrentAccount()
                                                busy = false
                                                res.onSuccess {
                                                    onAccountChanged(null)
                                                    onDismiss()
                                                }.onFailure { e ->
                                                    errorMsg = e.message
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Ano, smazat", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(onClick = { confirmDeleteAsk = false }) {
                                        Text("Zrušit", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isRegisterMode,
                            onClick = { isRegisterMode = false; errorMsg = null },
                            label = { Text("Přihlášení", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = isRegisterMode,
                            onClick = { isRegisterMode = true; errorMsg = null },
                            label = { Text("Registrace", maxLines = 1, softWrap = false) }
                        )
                    }

                    if (credentialBridge.isSupported) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    val saved = credentialBridge.loadCredentials()
                                    if (saved != null) {
                                        nick = saved.first
                                        secret = saved.second
                                        errorMsg = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🔑 Vyplnit uložený účet", maxLines = 1, softWrap = false)
                        }
                    }

                    OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it },
                        label = { Text("Přezdívka (Nick)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("Heslo nebo PIN (min. 4 znaky)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (currentNick != null) {
                Button(
                    onClick = {
                        firebase.logoutLocal()
                        onAccountChanged(null)
                        onDismiss()
                    }
                ) {
                    Text("Odhlásit se", maxLines = 1, softWrap = false)
                }
            } else {
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            errorMsg = null
                            val res = firebase.registerOrLogin(
                                nickInput = nick,
                                secretInput = secret,
                                createNew = isRegisterMode
                            )
                            res.onSuccess { account ->
                                credentialBridge.saveCredentials(account.nick, secret.trim())
                                busy = false
                                onAccountChanged(account.nick)
                                onDismiss()
                            }.onFailure { err ->
                                busy = false
                                errorMsg = err.message ?: "Chyba přihlášení."
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (busy) "Ověřuji..." else if (isRegisterMode) "Vytvořit účet" else "Přihlásit",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("Zavřít", maxLines = 1, softWrap = false)
            }
        }
    )
}

@Composable
fun OnlineLobbyScreen(
    firebase: FirebaseService,
    currentNick: String?,
    onBack: () -> Unit,
    onRequireAuth: () -> Unit,
    onCreateTableRequest: () -> Unit,
    onJoinTableRequest: (OnlineTable) -> Unit
) {
    var tables by remember { mutableStateOf<List<OnlineTable>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(currentNick) {
        while (true) {
            tables = firebase.fetchOpenAndMyTables()
            loading = false
            delay(3000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 42.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("← Zpět", maxLines = 1, softWrap = false)
            }
            Text("Online stoly 1v1", fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (currentNick == null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Pro hru člověk proti člověku je potřeba účet",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Přihlas se přezdívkou a heslem/PINem, rozmísti svou flotilu a založ stůl nebo přisedni k soupeři.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequireAuth,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Přihlásit / Registrovat hráče", maxLines = 1, softWrap = false)
                    }
                }
            }
        } else {
            Button(
                onClick = onCreateTableRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "+ Založit nový online stůl",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (loading) {
            CircularProgressIndicator()
        } else if (tables.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Text(
                    text = "Momentálně tu není žádný volný stůl. Založ první stůl a pozvi soupeře!",
                    modifier = Modifier.padding(18.dp),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            tables.forEach { t ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Stav: ${t.lastEvent}",
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (currentNick == null) {
                                    onRequireAuth()
                                } else {
                                    onJoinTableRequest(t)
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Přisednout", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LeaderboardScreen(
    firebase: FirebaseService,
    onBack: () -> Unit
) {
    val categories = listOf(
        "admiral" to "Admirál",
        "lovec" to "Lovec",
        "novacek" to "Nováček",
        "online" to "Online 1v1"
    )
    var selectedCat by remember { mutableStateOf("admiral") }
    var entries by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(selectedCat) {
        loading = true
        entries = firebase.fetchLeaderboard(selectedCat)
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 42.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("← Zpět", maxLines = 1, softWrap = false)
            }
            Text("Tabulky výsledků", fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { (key, label) ->
                FilterChip(
                    selected = selectedCat == key,
                    onClick = { selectedCat = key },
                    label = {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (loading) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (entries.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Text(
                    text = "V této kategorii zatím není žádný zapsaný výsledek. Přihlas se účtem a vyhraj první bitvu!",
                    modifier = Modifier.padding(18.dp),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            entries.forEachIndexed { idx, item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                modifier = Modifier.width(32.dp)
                            )
                            Column {
                                Text(
                                    text = item.nick,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val bestLabel = if (item.bestShots in 1..100) "${item.bestShots} ran" else "-"
                                Text(
                                    text = "Nejrychlejší výhra: $bestLabel",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${item.wins} V / ${item.losses} P",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
