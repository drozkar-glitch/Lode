# Lodě PM (`lode` / `cz.mares.lode`)

Klasická námořní bitva propiskou na čtverečkovaném papíru `10×10` pro **Android a iOS** (Kotlin Multiplatform + Compose Multiplatform Material 3).

## 1. Co aplikace dělá
- **Flotila 10 lodí (20 políček):** `1×` Křižník ve tvaru T (4 pole), `2×` Křižník (3 pole), `3×` Torpédoborec (2 pole) a `4×` Ponorka (1 pole) s přísným pravidlem zákazu dotyku stranou i rohem.
- **Rozmístění flotily (`Drag & Drop` i klepnutí):** přístavní dok, otáčení o `90°`, okamžitá detekce kolizí, náhodné vygenerování flotily a losování prvního výstřelu hodem kostkou.
- **3 úrovně offline AI bota:** `Nováček`, `Lovec` (šachovnicový lov a dorážení T-tvaru) a `Admirál` (taktická stavba flotily, pravděpodobnostní mapa a kompenzace okrajů).
- **Online bitvy 1v1 a Žebříčky TOP 50:** synchronizace přes Firebase Realtime Database (`europe-west1`, větev `/lode_pm`), atomický online hod kostkou, lokální statistiky v telefonu fungující 100% offline i bez účtu, nativní podpora Android Správce hesel (`CredentialManager 1.6.0`), syntetizované procedurální zvuky a haptika.
- **Zákonné prvky a vzhled:** vestavěný dialog GDPR / Zásad soukromí s proklikem na `https://xn--mare-j6a.eu/privacy.html`, souhlas a UGC validace přezdívek při registraci, okamžité trvalé smazání účtu i záznamů v aplikaci a třístavový přepínač vzhledu `Auto | ☀️ Den | 🌙 Noc`.

## 2. Architektura a klíčové soubory (KMP Varianta 2)
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`: AGP `9.5.3`, Gradle `9.9.3`, Kotlin `2.5.0`, Compose Multiplatform `1.13.0`, `compileSdk 37.2`, `minSdk 24`, `targetSdk 37`, JDK `21`.
- `:androidApp` (`androidApp/`): spouštěcí modul s R8 minifikací (`proguard-rules.pro`), 16 KB zarovnáním, `MainActivity.kt` (`enableEdgeToEdge()`), `AppPreviews.kt` (Light & Dark `@Preview` pro Google Android CLI) a 3D adaptivní ikonou bez textu.
- `:composeApp` (`composeApp/src/commonMain/kotlin/cz/mares/lode/`):
  - `App.kt` — navigace, hlavní obrazovka, přepínač motivu a pravidla hry.
  - `BattleshipModels.kt` & `BattleshipEngine.kt` — datové modely s předpočítanými rotacemi bez alokací, pravidla střelby a AI algoritmy bota.
  - `PaperGridCanvas.kt` — vykreslení čtverečkovaného sešitu, zvýraznění souřadnic, pulzující zaměřovač posledního výstřelu, kresba lodí propiskou, mini-radar a 3D kostky.
  - `PlacementScreen.kt` & `BattleScreen.kt` — přístavní dok s Drag & Drop a obrazovky bitvy (proti botovi i Online 1v1).
  - `OnlineLobbyScreen.kt` & `FirebaseService.kt` — přihlášení/registrace, online stoly 1v1, lokální i online žebříček TOP 50 a kompletní výmaz účtu.
  - `LegalDialogs.kt` — GDPR zásady ochrany osobních údajů, podmínky online hry a informace o provozovateli.
  - `SoundEffects.kt` (+ `.android.kt` / `.ios.kt`) — procedurální WAV syntezátor a haptická odezva s asynchronní inicializací mimo UI vlákno.
  - `PlatformBridge.kt` & `CredentialBridge.kt` (+ `.android.kt` / `.ios.kt`) — HTTP REST klient, preference a Android `CredentialManager`.
- `iosApp/`: SwiftUI hostitel (`ContentView.swift`, `Info.plist`) napojený na statický framework `ComposeApp` (`iosArm64`, `iosSimulatorArm64`).

## 3. Poslední provedené změny (prosinec 2026)
- Opravena KMP konfigurace pro Stavitel Aplikací: odstraněn nepodporovaný cíl `iosX64()`, zapnuta R8 minifikace + `proguard-rules.pro`, doplněny `@Preview` (`AppPreviews.kt`), CI zrcadla, `.gitignore` a `ITSAppUsesNonExemptEncryption` v iOS `Info.plist`.
- Doplněny zákonné prvky (GDPR dialog Zásad soukromí s odkazem na `mareš.eu/privacy.html`, souhlas a UGC validace přezdívek 3–18 znaků při registraci, kompletní výmaz účtu včetně otevřených online stolů).
- Optimalizován výkon a opravena logika: asynchronní načítání WAV zvuků s diskovou cache mimo UI vlákno, nulové alokace při 120Hz Drag & Drop a výpočtech AI, oprava šachovnicové parity bota, atomický `PATCH` u online kostek, ukončení pollingu po dohrání stolu, lokální offline statistiky a ochrana proti duplicitnímu započtení výsledku.
- Graficky vylepšena hlavní obrazovka, třístavový přepínač motivu `Auto | Den | Noc`, sešitové plátno se zvýrazněním souřadnic a animovaným zaměřovačem posledního výstřelu i potvrzovací dialogy při opuštění rozehrané bitvy.

## 4. Plán dalších úprav / TODO
- Otestovat a publikovat nový Release build přes GitHub Actions / Stavitel Aplikací (Google Play + Apple TestFlight / App Store).
- Volitelně do budoucna: lokální hra 2 hráčů na jednom telefonu/tabletu („Předej zařízení“).
