# 📋 Guide complet - Résolution des problèmes du service d'accessibilité

## 🔴 Problèmes identifiés
1. Le service d'accessibilité crash au démarrage
2. La permission ne persiste pas après activation
3. Message d'erreur "Exception dans une appli tierce"

## ✅ Solutions appliquées

### 1. **Correction du service d'accessibilité**
- ✅ Remplacé Timber par Android Log pour éviter les crashes
- ✅ Ajouté try-catch dans toutes les méthodes
- ✅ Gestion des versions d'API pour compatibilité
- ✅ Supprimé les restrictions de packages

### 2. **Correction de la configuration**
- ✅ Supprimé `settingsActivity` invalide du XML
- ✅ Supprimé `foregroundServiceType="specialUse"` qui causait des problèmes
- ✅ Ajouté `canPerformGestures="true"`

### 3. **Gestion de la persistance**
- ✅ Créé `PermissionStateManager` pour suivre l'état des permissions
- ✅ Détection automatique si le service est désactivé
- ✅ Message d'alerte si le service se désactive

## 🚀 Instructions complètes

### Étape 1 : Nettoyer et recompiler
```cmd
cd D:\Caurix_Android_2024\TREX

# Nettoyer le projet
gradlew clean

# Compiler
gradlew assembleDebug

# Installer
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### Étape 2 : Monitorer les logs (dans un nouveau terminal)
```cmd
cd D:\Caurix_Android_2024\TREX
debug_logs.bat
```

### Étape 3 : Activer le service d'accessibilité
1. **Lancer TREX**
2. **Aller dans l'onglet Capture**
3. **Cliquer "START CAPTURE"**
4. **Dans le dialog, cliquer "ACTIVER"**
5. **Dans les paramètres Android** :
   - Accessibilité → TREX
   - Activer le service
   - Lire et accepter l'avertissement
   - Cliquer OK

### Étape 4 : Vérifier l'activation
- Retourner dans TREX
- Le message "Service d'accessibilité non activé" devrait disparaître
- Le statut devrait passer à "Ready to capture"

## 🔍 Diagnostic des problèmes

### Si le service crash encore :

1. **Vérifier les logs** :
   ```bash
   adb logcat -d | grep -E "AutomationService|Exception|crash" > crash_log.txt
   ```

2. **Vérifier la version d'Android** :
   - Minimum requis : Android 5.0 (API 21)
   - Testé sur : Android 10-14

3. **Permissions système** :
   - Vérifier que l'app n'est pas en mode économie d'énergie
   - Désactiver les optimisations de batterie pour TREX

### Si la permission ne persiste pas :

1. **Dans les paramètres Android** :
   - Applications → TREX → Autorisations spéciales
   - Vérifier "Accessibilité" est bien activé

2. **Redémarrer le téléphone** (dernier recours)

## 📱 Configuration recommandée

### Paramètres Android à vérifier :
- ✅ **Accessibilité** → TREX → Activé
- ✅ **Applications** → TREX → Batterie → Pas d'optimisation
- ✅ **Notifications** → TREX → Toutes activées
- ✅ **Autorisations spéciales** → Afficher par-dessus d'autres applis → Activé

### Permissions requises :
- Service d'accessibilité ✅
- Affichage sur d'autres applications ✅
- Notifications ✅
- SMS (pour le scanner SMS) ✅

## 🛠️ Outils de debug

### Script de monitoring des logs :
```cmd
debug_logs.bat
```

### Vérifier l'état du service :
```bash
adb shell dumpsys accessibility | grep -A 5 "rex.transactions"
```

### Forcer l'arrêt et relancer :
```bash
adb shell am force-stop com.rex.transactions.debug
adb shell am start -n com.rex.transactions.debug/.presentation.ui.main.MainActivity
```

## ✨ Améliorations futures suggérées

1. **Notification persistante** quand le service est actif
2. **Auto-détection** des apps de paiement installées
3. **Guide visuel** dans l'app pour l'activation
4. **Backup** des transactions en cas de crash

## 📞 Support

Si les problèmes persistent après avoir suivi ce guide :
1. Capturer les logs complets
2. Noter la version d'Android
3. Décrire les étapes exactes qui causent le problème

Le service d'accessibilité devrait maintenant être stable et fonctionnel ! 🎉
