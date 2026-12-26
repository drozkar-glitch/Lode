package cz.mares.lode

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val PRIVACY_POLICY_URL = "https://xn--mare-j6a.eu/privacy.html"
const val DEVELOPER_WEB_URL = "https://xn--mare-j6a.eu/"

@Composable
fun LegalPrivacyDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "⚖️ Soukromí, podmínky a info",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LegalSectionCard(
                    title = "1. Provozovatel a správce údajů",
                    body = "Autorem a provozovatelem aplikace Lodě PM (cz.mares.lode) je Pavel Mareš (web mareš.eu). Aplikace je čistá logická hra zcela bez reklam, bez mikrotransakcí a bez sledovacích či marketingových SDK třetích stran."
                )

                LegalSectionCard(
                    title = "2. Offline hraní bez registrace",
                    body = "Hra proti botovi funguje plnohodnotně offline bez vytvoření účtu. Lokální statistiky, nastavení zvuku a volba barevného motivu se ukládají výhradně v paměti tvého zařízení."
                )

                LegalSectionCard(
                    title = "3. Zpracování údajů u online účtu (GDPR)",
                    body = "Pokud si dobrovolně vytvoříš hráčský účet pro online žebříček TOP 50 a hru 1v1, ukládají se v evropské databázi Google Firebase (europe-west1) pouze nezbytné technické údaje:\n" +
                        "• zvolená herní přezdívka (doporučujeme nepoužívat skutečné celé jméno),\n" +
                        "• jednosměrný kryptografický otisk hesla/PINu (SHA-256 hash — heslo se v čitelné podobě neukládá),\n" +
                        "• počet výher, proher a nejlepší výsledek v žebříčku a dočasný stav online herního stolu.\n" +
                        "Aplikace nesbírá e-mail, telefonní číslo, polohu, kontakty ani reklamní identifikátory. Na Androidu můžeš volitelně využít systémový Správce hesel."
                )

                LegalSectionCard(
                    title = "4. Právo na výmaz a správa účtu",
                    body = "Svůj online účet, výsledky v žebříčcích i aktivní herní stoly můžeš kdykoliv okamžitě a trvale smazat přímo v aplikaci v nabídce 👤 Hráčský účet → Smazat účet a záznamy."
                )

                LegalSectionCard(
                    title = "5. Pravidla online hry (UGC)",
                    body = "Ve veřejném žebříčku a u online stolů 1v1 je zakázáno používat vulgární, urážlivé nebo klamavé přezdívky či osobní údaje jiných osob. Provozovatel může nevhodné záznamy z veřejného žebříčku odstranit."
                )

                OutlinedButton(
                    onClick = {
                        try {
                            uriHandler.openUri(PRIVACY_POLICY_URL)
                        } catch (_: Throwable) {
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "🌐 Úplné zásady na mareš.eu/privacy.html",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Text(
                    text = "© 2026 Created by Pavel Mareš • Verze 1.0",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Zavřít")
            }
        }
    )
}

@Composable
private fun LegalSectionCard(
    title: String,
    body: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = body,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
