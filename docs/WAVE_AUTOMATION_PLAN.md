# Bilan des Corrections & Plan d'Action pour l'Automatisation de Wave

## 1. Résumé des corrections effectuées ✅

Au cours de cette session, nous avons résolu deux obstacles majeurs empêchant le fonctionnement normal de TREX :

### A. Problème du Scan SMS BATCH
* **Symptôme** : L'application détectait 300 SMS financiers mais n'arrivait à extraire aucune transaction (0 transactions trouvées).
* **Cause** : La clé API OpenAI en dur était expirée, ce qui générait des erreurs `401 Unauthorized` non remontées à l'interface utilisateur.
* **Solution** : 
  - Remplacement par votre nouvelle clé API fonctionnelle.
  - Implémentation de la méthode `validateApiKey()` pour vérifier le format de la clé et effectuer un micro-test avant de lancer le scan.
  - Ajout d'une gestion d'erreurs pour l'UI, affichant clairement un message si la clé est invalide ou expirée.

### B. Crash de l'Overlay de Capture Automatique
* **Symptôme** : Le clic sur "START CAPTURE" fermait immédiatement le `CaptureManager` en raison d'un crash de l'`OverlayService`.
* **Cause** : Le service essayait d'utiliser l'attribut Material `?attr/selectableItemBackgroundBorderless` dans le layout `overlay_widget.xml`, mais l'inflation se faisait avec le contexte brut du `Service` (qui ne possède pas de thème Material).
* **Solution** : 
  - Enveloppement du contexte via `ContextThemeWrapper(this, R.style.Theme_TREX)`.
  - Résolution du crash, permettant à la bulle flottante (widget overlay) d'apparaître et de fonctionner correctement (boutons Play/Pause/Stop).

---

## 2. Plan d'Action : Automatisation & Extraction dans Wave 📝

La prochaine étape consistera à coordonner le `CaptureManager`, l'`AutomationEngine` et le `WaveExtractor` pour piloter concrètement l'application Wave, en ouvrant l'application, en défilant vers la "Recherche" et en capturant les transactions une par une.

Voici le plan détaillé :

### Étape 2.1 : Détection et lancement de l'application Wave
- **Validation** : S'assurer que le package `com.wave.personal` est installé.
- **Lancement** : Appeler la méthode `AutomationEngine.launchApp()` pour mettre Wave au premier plan lorsque l'utilisateur (ou le script) clique sur Play dans le widget Overlay.
- **Temporisation** : Ajouter un `waitForWithRetry` pour s'assurer que Wave est bien au premier plan et complètement chargée.

### Étape 2.2 : Navigation vers l'historique (Clic sur "Recherche")
L'interface de Wave implique souvent d'accéder à une barre de recherche en bas ou à une liste "Historique" plus bas sur la page.
- **Scroll** : L'`AutomationEngine` effectuera un `scroll(DOWN)` pour atteindre la loupe de recherche ou le bouton ciblé.
- **Identification** : Mettre à jour `WaveSelectors.kt` si nécessaire pour trouver le texte "Rechercher", l'icône de loupe, ou l'onglet "Historique".
- **Interaction** : Une fois le noeud repéré, l'AccessibilityService exécutera un clic (`performClick()`) pour ouvrir l'écran regroupant toutes les transactions.

### Étape 2.3 : Analyse d'écran et Extraction individuelle (One-by-One)
Dès que l'écran des transactions apparaît, lancer la boucle d'extraction :
- **Identification des Noeuds** : Récupérer les blocs de transactions affichées (les `nodeInfo` de la liste).
- **Parsing** : Extraire pour chaque noeud :
  - **Montant** (avec/sans le sigle FCA).
  - **Date** ou le temps relatif.
  - **Destinataire/Expéditeur** (texte principal du nœud).
  - **Type/Référence** : Pour qualifier si c'est un envoi, une réception ou un paiement.
- **Rythme** : Traiter les transactions une par une et valider instantanément les données pour éviter l'échec global.

### Étape 2.4 : Pagination (Scroll et évitement des doublons)
- Après extraction des éléments visibles, faire défiler la page (`scroll(DOWN)`).
- **Génération d'Identifiant Unique (Clé)** : Comme l'arbre UI ne donne pas d'ID stable aux éléments listés, utiliser le triptyque `(Montant + Date + Destinataire)` comme ID de déduplication. Si une transaction a déjà été lue sur l'écran précédent, elle est ignorée.
- **Critère d'arrêt** : Si deux swipes consécutifs ne ramènent aucune nouvelle transaction, l'extracteur arrête le processus.

### Étape 2.5 : Enregistrement et UI
- Le `WaveExtractor` renvoie la liste complète des objets `ExtractedData`.
- Le système met à jour la base de données Room.
- Le widget d'Overlay compte en temps réel (`Transations: X`).
- Reprendre le contrôle vers l'application TREX à la fin (ou afficher une notification de succès).

---
**On est prêts à implémenter cela ! Dites-moi si cette vue d'ensemble vous convient avant de coder le `WaveExtractor`.**
