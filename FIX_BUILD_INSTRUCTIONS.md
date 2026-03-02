# 🚀 Instructions pour résoudre l'erreur OverlayViewModel

## Résumé du problème
Le build échoue car il essaie d'injecter un `@HiltViewModel` dans un Service, ce qui n'est pas autorisé par Android.

## Solution appliquée
1. ✅ **OverlayViewModel.kt** → renommé en **OverlayViewModel.kt.unused** 
2. ✅ **OverlayService** utilise maintenant **OverlayManager** (pas de ViewModel)
3. ✅ Scripts de nettoyage créés

## 🔧 Étapes pour compiler le projet

### Option 1 : Nettoyage rapide (Windows)
```cmd
cd D:\Caurix_Android_2024\TREX
clean_build.bat
```

### Option 2 : Nettoyage avec Gradle
```cmd
cd D:\Caurix_Android_2024\TREX
gradlew deepClean
gradlew clean
gradlew build
```

### Option 3 : Dans Android Studio
1. **Build** → **Clean Project**
2. **File** → **Invalidate Caches...** → cochez toutes les options → **Invalidate and Restart**
3. Après redémarrage : **Build** → **Rebuild Project**

### Si l'erreur persiste encore
```cmd
# Nettoyage manuel complet
cd D:\Caurix_Android_2024\TREX
rd /s /q .gradle
rd /s /q app\build
rd /s /q build
gradlew --stop
```

## ✅ Vérification
Après le build réussi, vérifiez que :
- L'app compile sans erreur
- OverlayService démarre correctement
- La capture d'écran fonctionne

## 📝 Notes importantes
- **OverlayManager** remplace le ViewModel pour la logique du Service
- Si vous avez besoin d'un ViewModel pour l'UI, créez un nouveau `OverlayUIViewModel` qui utilise `OverlayManager`
- Cette architecture respecte les bonnes pratiques Android

## 🎯 Architecture finale
```
OverlayService (Service)
    ↓ @Inject
OverlayManager (Singleton)
    ↓ @Inject  
CaptureManager
    ↓
[OpenAI, Repository, etc.]
```

Bonne compilation ! 🚀
