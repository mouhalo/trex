# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projet

**TREX** (Transaction Register Expert) - Application Android pour automatiser la capture et l'analyse des transactions financieres mobiles au Senegal (Orange Money, Wave, Wari, Free Money) via GPT-4o Vision (screenshots de modals) et analyse SMS (GPT-3.5).

## Commandes de Build

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Installer sur device/emulateur
./gradlew installDebug

# Tests unitaires
./gradlew test

# Tests instrumentalisés (device requis)
./gradlew connectedAndroidTest

# Nettoyage standard
./gradlew clean

# Nettoyage profond (caches Gradle, .idea, generated)
./gradlew deepClean
```

## Configuration Android

- **Namespace** : `com.rex.transactions`
- **minSdk** : 28 / **targetSdk** : 34 / **compileSdk** : 34
- **Kotlin** : 1.9.24, **JVM target** : 1.8
- **Debug suffix** : `.debug` (applicationId = `com.rex.transactions.debug`)
- **ViewBinding** et **BuildConfig** activés
- **Room schema export** : `app/schemas/`

## Architecture

Clean Architecture + MVVM avec Dagger Hilt.

```
presentation/ (Fragments + ViewModels + ViewBinding)
    ↓ observe
domain/       (Entities + UseCases + Repository interfaces)
    ↓ implémente
data/         (Room DB + Retrofit/OpenAI + Repository impls)
```

### Couches et responsabilités

- **`domain/entities/`** : Modeles metier purs (`Transaction`, `Settings`, `WalletConfig`). Pas de dependances Android.
- **`domain/usecases/`** : Logique metier isolee, un use case par action.
- **`domain/repository/`** : Interfaces (contrats) des repositories.
- **`data/repository/`** : Implementations des repositories (bridge Entity DB ↔ Domain).
- **`data/local/database/`** : Room DB (`RexDatabase` v3), entities DB, DAOs, migrations.
- **`data/remote/`** : API OpenAI via Retrofit (GPT-4o Vision pour extraction screenshots, GPT-3.5 pour SMS).
- **`presentation/ui/`** : Fragments MVVM par feature (home, capture, sms, transactions, statistics, settings).
- **`di/`** : 9 modules Hilt (`DatabaseModule`, `NetworkModule`, `OpenAIModule`, `RepositoryModule`, `UseCaseModule`, `CaptureModule`, `AutomationModule`, `OverlayModule`, `ServiceModule`).

### Modules specifiques au domaine

- **`automation/`** : Moteur d'automatisation UI via AccessibilityService. Extracteurs par wallet (Wave implemente). Contient `AutomationEngine`, extracteurs, selectors, validation, `TransactionConformityChecker`.
- **`capture/`** : `CaptureManager` orchestre le pipeline Vision (screenshots → GPT-4o → conformite → sauvegarde). `ScreenshotCapture` utilise `AccessibilityService.takeScreenshot()`. `TransactionMapper` convertit les donnees extraites.
- **`overlay/`** : Service flottant (widget play/pause/stop) en bas de l'ecran pour controler la capture sans quitter l'app cible.

### Navigation

Navigation Component avec BottomNavigationView (5 onglets). Start destination : `navigation_home`.
Graph : `res/navigation/mobile_navigation.xml`
Destinations : Home → Capture → SMS Scanner → Transactions → Statistics → Settings.

### Base de donnees

Room v2.6.1, version schema = 3.
- Tables : `transactions`, `settings`, `capture_history`, `capture_sessions`
- Migration 1→2 : ajout colonne `wallet_packages`
- Migration 2→3 : ajout tables `capture_history` (dedup Vision) et `capture_sessions` (suivi sessions)
- Callback `onCreate` : insertion settings par defaut
- Nom DB : `rex_database`

### Pipeline Vision (extraction Wave)

Flux en 3 phases, traitement par lots de 15 screenshots :

```
Phase 1 (gratuit) : AccessibilityService scan la liste Wave
  → Verifie montant+date dans capture_history → skip les deja connus

Phase 2a (local) : Ouvre modals des nouvelles tx, prend screenshots (540px, JPEG 70%)
Phase 2b (API) : Envoie batch de 5 images a GPT-4o Vision → JSON structure
Phase 2c (local) : TransactionConformityChecker rejette coffre/annule/doublons

Phase 3 : Sauvegarde transactions conformes + historise dans capture_history
```

Composants cles :
- **`VisionExtractionService`** : encode images base64, envoie batches de 5 a GPT-4o, parse JSON
- **`TransactionConformityChecker`** : valide les resultats Vision (rejette coffre, annule, sans ID, doublons)
- **`ScreenshotCapture`** : utilise `AccessibilityService.takeScreenshot()` (API 30+)
- **`CaptureHistoryDao`** : dedup par montant+date, historise par transaction_reference
- **`CaptureSessionDao`** : suivi sessions (dates, compteurs, statut)

6 types de modals Wave reconnus : ENVOI_P2P, RECEPTION_P2P, PAIEMENT_MARCHAND, ACHAT_CARTE, COFFRE_DEPOT, COFFRE_RETRAIT, PAIEMENT_FACTURE, ACHAT_CREDIT, VIREMENT_BANCAIRE, CODE_WOYOFAL

## Conventions

- **Langage UI** : Francais (strings.xml en francais)
- **Logging** : Timber (pas de `Log.d` / `println`)
- **Async** : Coroutines + Flow/StateFlow (pas de callbacks)
- **DI** : Tout passe par Hilt. `@HiltAndroidApp` sur `RexApplication`, `@AndroidEntryPoint` sur Activities/Fragments.
- **Annotations Room** : kapt (pas KSP)
- **Dates** : ThreeTenABP (`org.threeten.bp.LocalDateTime`)
- **Permissions** : EasyPermissions (`pub.devrel:easypermissions`)
- **Images** : Glide

## Services Android declares

1. **`ScreenCaptureService`** (foreground, mediaProjection) : capture d'ecran
2. **`OverlayService`** (foreground, dataSync) : widget flottant
3. **`AutomationAccessibilityService`** : automatisation UI par accessibilite
4. **`SMSReceiver`** (BroadcastReceiver) : reception SMS en temps reel

## Points d'attention

- L'app demande 18 permissions (SMS, overlay, accessibilite, stockage, etc.). Le dialog `PermissionsDialogFragment` gere les demandes.
- Les extracteurs wallet sont dans `automation/extractors/` - seul Wave est implemente. Les autres wallets suivent le meme pattern (`BaseExtractor`).
- La cle API OpenAI est hardcodee en fallback dans `CaptureManager` et `OpenAIService`. En production, utiliser les Settings (Room).
- Le build debug a un applicationId suffix `.debug` - les deux variantes peuvent coexister sur un device.
- L'`AccessibilityService` doit avoir `canTakeScreenshot="true"` dans `res/xml/accessibility_service_config.xml`. Apres modification, il faut desactiver/reactiver le service dans les parametres Android.
- L'overlay est positionne en bas de l'ecran (`Gravity.BOTTOM | CENTER_HORIZONTAL`) pour ne pas masquer les modals Wave.
- Les screenshots sont redimensionnes a 540px de large et compresses en JPEG 70% (~50KB) avant envoi a l'API.
- OkHttp logging est en mode BASIC (pas BODY) pour eviter de saturer logcat avec les base64.
- Timeouts API : 30s connect, 120s read/write.
