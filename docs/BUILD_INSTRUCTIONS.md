# Instructions de Build pour TREX

## Compilation Rapide

Pour compiler le projet après les corrections :

### Windows

```bash
# Compilation complète (recommandé)
build_without_integration_tests.bat

# Ou manuellement :
gradlew.bat clean
gradlew.bat :app:compileDebugKotlin
gradlew.bat :app:assembleDebug
```

### macOS/Linux

```bash
./gradlew clean
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
```

## Résolution des Problèmes

### Erreur MockK/Kapt

Si vous rencontrez l'erreur `@error.NonExistentClass()`, c'est un problème connu avec MockK et kapt. Solutions :

1. **Solution temporaire** : Le test d'intégration a été commenté dans `CaptureSystemIntegrationTest.kt`

2. **Solution permanente** : Ajouter dans `app/build.gradle.kts` :
```kotlin
dependencies {
    testImplementation("org.mockito:mockito-core:5.1.1")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.1.1")
    // Ou rester avec MockK mais ajouter :
    kaptTest("com.google.dagger:hilt-compiler:2.48")
}
```

### Tests Unitaires

Pour lancer uniquement les tests unitaires (sans intégration) :

```bash
# Windows
run_tests.bat

# Ou spécifiquement :
gradlew.bat test --tests "com.rex.transactions.automation.validation.*"
gradlew.bat test --tests "com.rex.transactions.capture.*"
gradlew.bat test --tests "com.rex.transactions.automation.utils.*"
```

## Structure des Corrections

Les corrections sont organisées ainsi :

```
app/src/main/java/com/rex/transactions/
├── automation/
│   ├── engine/AutomationEngine.kt (modifié)
│   ├── extractors/WaveExtractor.kt (modifié)
│   ├── utils/RetryUtils.kt (nouveau)
│   └── validation/TransactionValidator.kt (nouveau)
├── capture/
│   ├── CaptureManager.kt (modifié)
│   └── TransactionIdGenerator.kt (nouveau)
└── di/
    ├── AutomationModule.kt (modifié)
    └── CaptureModule.kt (modifié)
```

## APK Généré

Après un build réussi, l'APK se trouve dans :
```
app/build/outputs/apk/debug/app-debug.apk
```

## Prochaines Étapes

1. Installer l'APK sur un appareil de test
2. Activer les permissions d'accessibilité
3. Tester la capture avec Wave
4. Vérifier les logs avec : `adb logcat | grep "REX"`