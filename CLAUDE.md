# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projet

**TREX** (Transaction Register Expert) - Application Android pour automatiser la capture et l'analyse des transactions financieres mobiles au Senegal (Orange Money, Wave, Wari, Free Money). Deux modes d'extraction : **Local** (parsing AccessibilityService, gratuit, par defaut) et **Vision** (GPT-4o, fallback). Analyse SMS via GPT-3.5.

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
- **`capture/`** : `CaptureManager` orchestre les pipelines d'extraction. Mode **Local** (par defaut) : `LocalExtractionService` + `ModalTextParser` parsent les noeuds texte du modal. Mode **Vision** (fallback) : screenshots → GPT-4o → JSON. `ScreenshotCapture`, `TransactionMapper` pour la conversion.
- **`capture/local/`** : `ModalTextParser` (pure Kotlin, testable) detecte 15 types de transactions Wave par pattern matching sur la description. `LocalExtractionService` (Hilt) orchestre lecture rootNode → parsing → ExtractedData.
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

### Pipeline Local (extraction Wave — par defaut, gratuit)

Flux en 2 phases, traitement transaction par transaction :

```
Phase 1 (gratuit) : AccessibilityService scan la liste Wave
  → Verifie montant+date dans capture_history → skip les deja connus

Phase 2 (local) : Ouvre modal de chaque nouvelle tx
  → LocalExtractionService lit tous les noeuds texte du rootNode
  → ModalTextParser detecte le type par pattern matching sur la description
  → Extrait paires label-valeur (Statut, Frais, Date, ID, etc.)
  → Rejette coffre/cadeau/carte prepayee/annule (isInternal ou sans ID)
  → Sauvegarde transactions conformes + historise dans capture_history
```

Composants cles :
- **`ModalTextParser`** : pure Kotlin, detecte 15 types Wave, extraction label-valeur
- **`LocalExtractionService`** : Hilt singleton, orchestre rootNode → textes → parsing
- **`CaptureHistoryDao`** : dedup par montant+date, historise par transaction_reference
- **`CaptureSessionDao`** : suivi sessions (dates, compteurs, statut)

### Pipeline Vision (fallback, payant)

Flux en 3 phases, traitement par lots de 15 screenshots :

```
Phase 1 (gratuit) : AccessibilityService scan la liste Wave
Phase 2 (API) : Screenshots modals → GPT-4o Vision → JSON → ConformityChecker
Phase 3 : Sauvegarde transactions conformes
```

Composants : `VisionExtractionService`, `TransactionConformityChecker`, `ScreenshotCapture`

### 15 types de modals Wave reconnus

ENVOI_P2P, RECEPTION_P2P, RECEPTION_MARCHAND, PAIEMENT_MARCHAND, PAIEMENT_FACTURE, CODE_WOYOFAL, ACHAT_CREDIT, ACHAT_CARTE, VIREMENT_BANCAIRE_IN, VIREMENT_BANCAIRE_OUT, RETRAIT, TRANSFERT_CARTE (interne), COFFRE (interne), CADEAU_WAVE (interne), UNKNOWN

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
4. **`SMSReceiver`** (BroadcastReceiver) : reception SMS en temps reel — **desactive dans le manifest** (classe non implementee, provoquait un crash `ClassNotFoundException` qui tuait le service d'accessibilite)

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
- Le `SMSReceiver` est commente dans le manifest car la classe n'existe pas encore. Le declarer sans classe provoque un `ClassNotFoundException` qui crash tout le processus (y compris l'`AccessibilityService`).
- Le scroll de capture ciblee (periode lointaine) utilise un mecanisme `reachedTargetPeriod` pour eviter que les chevauchements de pages pendant le scroll rapide ne declenchent l'arret premature (`consecutiveEmptyPages`). Limites : 200 pages max, 5 pages vides consecutives apres avoir atteint la periode cible.
