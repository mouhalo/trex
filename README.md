# 📱 TREX - Transaction Register Expert

<div align="center">
  <img src="docs/logo.png" alt="TREX Logo" width="200" height="200" />
  
  [![Android](https://img.shields.io/badge/Android-28%2B-green.svg)](https://developer.android.com)
  [![Kotlin](https://img.shields.io/badge/Kotlin-1.9.0-blue.svg)](https://kotlinlang.org)
  [![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
  [![Build Status](https://img.shields.io/badge/Build-Passing-brightgreen.svg)](https://github.com/mouhalo/trex)
</div>

## 🚀 À propos

**TREX** (Transaction Register Expert) est une application Android innovante conçue pour automatiser la capture et l'analyse des transactions financières mobiles au Sénégal. L'application utilise l'intelligence artificielle (OpenAI GPT) pour extraire automatiquement les informations de transactions depuis les SMS bancaires et les captures d'écran.

### 🎯 Objectifs principaux

- **Automatisation complète** : Capture automatique des transactions via SMS et screenshots
- **Intelligence Artificielle** : Utilisation d'OpenAI GPT pour l'analyse et l'extraction de données
- **Gestion simplifiée** : Centralisation de toutes les transactions mobiles money
- **Analyse avancée** : Statistiques détaillées et rapports personnalisés

## ✨ Fonctionnalités principales

### 📸 Capture automatique
- Capture d'écran automatique avec défilement intelligent
- Analyse OCR en temps réel via OpenAI Vision API
- Détection automatique des transactions financières

### 📱 Scanner SMS
- Lecture automatique des SMS bancaires
- Support des principaux services : Orange Money, Wave, Wari, Free Money
- Analyse BATCH ultra-rapide (30 SMS en ~5 secondes)
- Extraction précise avec taux de confiance élevé (95%)

### 💾 Gestion des données
- Stockage local sécurisé avec Room Database
- Synchronisation automatique
- Export des données (JSON, CSV)
- Sauvegarde et restauration

### 📊 Statistiques et rapports
- Tableau de bord interactif
- Graphiques de tendances
- Analyse par service financier
- Bilans mensuels automatiques

### 🎨 Interface moderne
- Material Design 3
- Mode sombre/clair
- Navigation intuitive
- Animations fluides

## 🛠️ Stack technique

### Architecture
- **Pattern** : MVVM (Model-View-ViewModel)
- **Architecture** : Clean Architecture avec séparation des couches
- **Injection de dépendances** : Dagger Hilt

### Technologies principales
- **Langage** : Kotlin
- **UI** : Material Design 3, View Binding
- **Base de données** : Room
- **Réseau** : Retrofit, OkHttp
- **Coroutines** : Pour la programmation asynchrone
- **Navigation** : Navigation Component

### Services externes
- **OpenAI GPT-4 Vision** : Pour l'OCR des captures d'écran
- **OpenAI GPT-3.5-turbo** : Pour l'analyse des SMS

## 📋 Prérequis

- Android Studio Arctic Fox ou plus récent
- JDK 8 ou supérieur
- Android SDK 28+ (Android 9.0)
- Clé API OpenAI (pour les fonctionnalités d'IA)

## 🚀 Installation

### 1. Cloner le repository

```bash
git clone https://github.com/mouhalo/trex.git
cd trex
```

### 2. Configuration de l'API OpenAI

1. Créez un compte sur [OpenAI](https://platform.openai.com)
2. Générez une clé API
3. Dans l'application, accédez aux Paramètres > Configuration
4. Entrez votre clé API OpenAI

### 3. Build et installation

```bash
# Build debug
./gradlew assembleDebug

# Installation sur device/émulateur
./gradlew installDebug
```

## 📱 Utilisation

### Premier lancement
1. Accordez les permissions nécessaires (SMS, Stockage)
2. Configurez votre clé API OpenAI
3. Sélectionnez vos services financiers préférés

### Scanner des SMS
1. Appuyez sur "Scanner SMS" depuis l'écran d'accueil
2. Sélectionnez les expéditeurs à analyser
3. Lancez le scan - l'IA analysera automatiquement vos SMS

### Capture d'écran automatique
1. Ouvrez votre application mobile money
2. Lancez la capture depuis TREX
3. L'application capturera et analysera automatiquement les transactions

## 🏗️ Structure du projet

```
TREX/
├── app/
│   └── src/
│       └── main/
│           └── java/com/rex/transactions/
│               ├── data/           # Couche de données
│               │   ├── local/      # Base de données Room
│               │   ├── remote/     # Services API (OpenAI)
│               │   └── repository/ # Implémentation des repositories
│               ├── domain/         # Logique métier
│               │   ├── entities/   # Modèles de domaine
│               │   ├── repository/ # Interfaces des repositories
│               │   └── usecases/   # Cas d'usage
│               ├── presentation/   # Couche présentation
│               │   └── ui/         # Fragments et ViewModels
│               ├── di/             # Modules Dagger Hilt
│               └── utils/          # Utilitaires
```

## 🤝 Contribution

Les contributions sont les bienvenues ! Pour contribuer :

1. Forkez le projet
2. Créez votre branche (`git checkout -b feature/AmazingFeature`)
3. Committez vos changements (`git commit -m 'Add some AmazingFeature'`)
4. Pushez vers la branche (`git push origin feature/AmazingFeature`)
5. Ouvrez une Pull Request

## 📄 License

Ce projet est sous licence MIT. Voir le fichier [LICENSE](LICENSE) pour plus de détails.

## 👥 Équipe

- **Mouhalo** - Développeur principal - [@mouhalo](https://github.com/mouhalo)

## 📞 Contact

Pour toute question ou suggestion :
- Email : contact@trex-app.com
- Issues : [GitHub Issues](https://github.com/mouhalo/trex/issues)

## 🙏 Remerciements

- OpenAI pour leur API exceptionnelle
- La communauté Android pour leur soutien
- Tous les contributeurs du projet

---

<div align="center">
  Made with ❤️ in Senegal 🇸🇳
</div>
