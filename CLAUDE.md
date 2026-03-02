# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projet

**TREX** (Transaction Register Expert) - Application Android pour automatiser la capture et l'analyse des transactions financières mobiles au Sénégal (Orange Money, Wave, Wari, Free Money) via OCR (OpenAI Vision) et analyse SMS (GPT-3.5).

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
- **`data/local/database/`** : Room DB (`RexDatabase` v2), entities DB, DAOs, migrations.
- **`data/remote/`** : API OpenAI via Retrofit (GPT-4 Vision pour OCR, GPT-3.5 pour SMS).
- **`presentation/ui/`** : Fragments MVVM par feature (home, capture, sms, transactions, statistics, settings).
- **`di/`** : 9 modules Hilt (`DatabaseModule`, `NetworkModule`, `OpenAIModule`, `RepositoryModule`, `UseCaseModule`, `CaptureModule`, `AutomationModule`, `OverlayModule`, `ServiceModule`).

### Modules specifiques au domaine

- **`automation/`** : Moteur d'automatisation UI via AccessibilityService. Extracteurs par wallet (Wave implementé). Contient `AutomationEngine`, extracteurs, selectors, validation.
- **`capture/`** : `CaptureManager` orchestre la capture d'ecran (MediaProjection), `TransactionMapper` convertit les donnees extraites.
- **`overlay/`** : Service flottant (widget play/pause/stop) pour controler la capture sans quitter l'app cible.

### Navigation

Navigation Component avec BottomNavigationView (5 onglets). Start destination : `navigation_home`.
Graph : `res/navigation/mobile_navigation.xml`
Destinations : Home → Capture → SMS Scanner → Transactions → Statistics → Settings.

### Base de donnees

Room v2.6.1, version schema = 2.
- Tables : `transactions`, `settings`
- Migration 1→2 : ajout colonne `wallet_packages`
- Callback `onCreate` : insertion settings par defaut
- Nom DB : `rex_database`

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
- La cle API OpenAI est stockee dans les Settings (Room), pas dans le code source.
- Le build debug a un applicationId suffix `.debug` - les deux variantes peuvent coexister sur un device.
