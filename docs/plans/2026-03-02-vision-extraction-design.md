# Design : Extraction de transactions Wave par GPT Vision

**Date** : 2 mars 2026
**Statut** : Approuve
**Auteur** : TREX Team

## Resume

Remplacer l'extraction de transactions Wave par parsing regex (AccessibilityService) par une approche hybride :
- **Phase 1** (gratuit) : scan rapide de la liste via AccessibilityService pour identifier les nouvelles transactions
- **Phase 2** (GPT-4o Vision) : capture d'ecran de chaque modal de detail, envoi par batch de 5-10 images a l'API Vision pour extraction JSON structuree

Objectif : passer de ~70-80% de fiabilite a ~95-98%, tout en optimisant les couts (~$0.14/mois/utilisateur).

## Contexte et probleme

### Systeme actuel
L'extraction repose sur `WaveExtractor` qui :
1. Navigue dans Wave via `AutomationAccessibilityService`
2. Ouvre chaque modal de transaction une par une
3. Parse le texte brut des noeuds d'accessibilite avec des regex (montants F CFA, dates francaises, etc.)
4. Valide via `TransactionValidator` (scoring de confiance >= 0.4)

### Problemes identifies
- **Montants mal parses** : les noeuds texte sont fragmentes ou mal ordonnes
- **Dates incorrectes** : les formats francais (fevr., hier, etc.) ne sont pas toujours convertis
- **Beneficiaire manquant** : le nom/numero est parfois rate ou mal identifie
- **Navigation fragile** : les modals ne s'ouvrent pas toujours, elements non trouves
- **Maintenance couteuse** : chaque changement d'UI Wave casse les regex et resource IDs

## Decision

### Approche choisie : Hybride Liste (gratuit) + Vision sur modals (batch)

Trois approches evaluees :

| Approche | Cout/mois/user | Fiabilite | Vitesse | Choix |
|----------|---------------|-----------|---------|-------|
| A. Vision chaque modal | ~$1.80 | 99% | Lente (90-120s) | Non |
| B. Hybride AccessibilityService + Vision fallback | ~$0.36-0.72 | 85-95% | Moderee | Non |
| **C. Liste gratuite + Vision modals batch** | **~$0.14** | **95-98%** | **Rapide (10-15s)** | **Oui** |

## Architecture

### Flux principal

```
Phase 1 : SCAN RAPIDE (gratuit, AccessibilityService)
  Naviguer vers historique Wave
  Pour chaque ligne visible :
    Lire date + montant via AccessibilityService (texte)
    Verifier dans capture_history (Room) : couple date+montant existe ?
    Si OUI : skip
    Si NON : marquer "a capturer"
  Si toutes lignes connues : scroll ou STOP

Phase 2a : COLLECTE SCREENSHOTS (local)
  Pour chaque transaction "a capturer" :
    Ouvrir modal (click) → attendre 800ms
    Screenshot (MediaProjection) → stocker Bitmap
    Fermer modal (back) → attendre 800ms
  Accumuler par batch de 5-10

Phase 2b : EXTRACTION BATCH (GPT-4o Vision API)
  Envoyer batch de 5-10 images en 1 appel API
  Prompt optimise couvrant 6 types de modals Wave
  Reponse : JSON array structure

Phase 2c : VERIFICATION CONFORMITE (local)
  TransactionConformityChecker valide chaque entree :
    Champs obligatoires presents
    is_internal == true → rejete (coffre)
    status == "ANNULE" → rejete ou marque
    transaction_id pas deja dans capture_history

Phase 3 : PERSISTANCE
  Sauvegarder transactions conformes dans `transactions`
  Historiser dans `capture_history`
  Mettre a jour `capture_sessions`

Scroll → Repeter Phase 1-3
Condition d'arret : toutes lignes connues OU max scrolls atteint
```

### Composants nouveaux

#### `VisionExtractionService`
- Responsabilite : encoder les screenshots et les envoyer a GPT-4o Vision en batch
- Entree : `List<Bitmap>` (batch de 5-10)
- Sortie : `List<VisionTransaction>` (JSON parse)
- Utilise l'API OpenAI Chat Completions avec multiple `image_url` content blocks

#### `TransactionConformityChecker`
- Responsabilite : valider la conformite de chaque transaction extraite avant sauvegarde
- Entree : `List<VisionTransaction>`
- Sortie : `ConformityResult { conformes: List<ExtractedData>, rejetes: List<RejectedTx> }`
- Regles : champs obligatoires, montant > 0, date parseable, type reconnu, pas de coffre, pas d'annule

#### `ScreenshotCapture`
- Responsabilite : capturer l'ecran via MediaProjection et retourner un Bitmap
- Compresse en JPEG qualite 85%
- Encode en base64 pour l'API

### Composants modifies

#### `WaveExtractor` (simplification majeure)
- AVANT : navigate → ouvrir modal → parser texte via regex → fermer modal
- APRES : navigate → lire liste (dates/montants) → ouvrir modals des nouvelles → screenshot → fermer
- Suppression du parsing regex complexe, remplacement par screenshots

#### `OverlayService`
- Deplacer le widget flottant vers le bas de l'ecran (au lieu du coin superieur gauche)
- Evite de masquer le contenu des modals Wave

#### `CaptureManager`
- Integration du nouveau flow Vision batch
- Ajout de la logique d'historisation (capture_history, capture_sessions)

## Base de donnees

### Nouvelle table : `capture_history`

```sql
CREATE TABLE capture_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    transaction_reference TEXT NOT NULL UNIQUE,
    amount REAL NOT NULL,
    transaction_date TEXT NOT NULL,
    direction TEXT NOT NULL,
    recipient TEXT,
    capture_session_id TEXT NOT NULL,
    captured_at TEXT NOT NULL,
    page_index INTEGER NOT NULL
);

CREATE INDEX idx_capture_quick_match
    ON capture_history(amount, transaction_date);
CREATE INDEX idx_capture_session
    ON capture_history(capture_session_id);
CREATE INDEX idx_capture_date_range
    ON capture_history(transaction_date DESC);
```

### Nouvelle table : `capture_sessions`

```sql
CREATE TABLE capture_sessions (
    id TEXT PRIMARY KEY,
    started_at TEXT NOT NULL,
    ended_at TEXT,
    first_transaction_date TEXT,
    last_transaction_date TEXT,
    transactions_found INTEGER DEFAULT 0,
    transactions_new INTEGER DEFAULT 0,
    transactions_skipped INTEGER DEFAULT 0,
    pages_scrolled INTEGER DEFAULT 0,
    status TEXT DEFAULT 'IN_PROGRESS'
);
```

### Migration Room : version 2 → 3
Ajouter les deux nouvelles tables via `Migration(2, 3)`.

## Prompt GPT Vision

```
SYSTEME : Tu es un extracteur de donnees de transactions financieres Wave (Senegal).
Je t'envoie {N} captures d'ecran de modals de detail de l'application Wave.
Chaque image correspond a UNE transaction.

REGLES D'EXTRACTION :
1. Le "." dans les montants est un separateur de MILLIERS, pas de decimales
   (5.000F = 5000 FCFA, 300.000F = 300000 FCFA, 38.611F = 38611 FCFA)
2. Si le montant en header est partiellement masque,
   utilise le champ "Montant recu" ou deduis-le des details visibles
3. Les transactions "Transfert vers coffre" ou "Transfert depuis coffre"
   sont INTERNES → is_internal = true
4. Le statut peut etre "Effectue" ou "Annule"

TYPES DE TRANSACTIONS A RECONNAITRE :
- ENVOI_P2P : "A [nom] [telephone]" - envoi d'argent a une personne
- RECEPTION_P2P : "De [nom] [telephone]" - reception d'argent
- PAIEMENT_MARCHAND : "Paiement [nom marchand]" - paiement chez commercant
- PAIEMENT_FACTURE : "Paye SEN'EAU/Senelec/Rapido [ref]" - factures
- ACHAT_CREDIT : "Achat credit pour le [telephone]" - credit telephonique
- ACHAT_CARTE : "Achat chez [marchand]" - achat par carte virtuelle
- VIREMENT_BANCAIRE : "Virement bancaire vers/du ••[4 chiffres]"
- CODE_WOYOFAL : "Code Woyofal: [numeros]" - code electricite
- COFFRE_DEPOT : "Transfert vers coffre" - depot interne
- COFFRE_RETRAIT : "Transfert depuis coffre" - retrait interne

FORMAT JSON STRICT - retourne exactement {N} elements :
[
  {
    "image_index": 1,
    "transaction_id": "T_XXXX ou pct-XXXX (null si coffre)",
    "amount": 5000,
    "fee": 100,
    "date": "2026-02-19 18:19",
    "counterpart": "Nom Prenom ou Nom Marchand",
    "phone": "77 XXX XX XX (null si non visible)",
    "type": "ENVOI_P2P",
    "status": "EFFECTUE",
    "is_internal": false,
    "balance_after": 13611,
    "description": "texte descriptif sous le montant"
  }
]

CHAMPS :
- transaction_id : l'ID sur le modal (champ "ID de transaction"). null pour les coffres
- amount : montant ABSOLU en FCFA (sans signe, sans "F"). Ex: 5.000F → 5000
- fee : frais en FCFA (champ "Frais"). 0 si "0F", null si non visible
- date : format "YYYY-MM-DD HH:mm" (convertir "19 fevr. 2026 6:19 PM" → "2026-02-19 18:19")
- counterpart : nom du destinataire/expediteur/marchand
- phone : numero de telephone si visible, sinon null
- type : un des types listes ci-dessus
- status : "EFFECTUE" ou "ANNULE"
- is_internal : true UNIQUEMENT si coffre (depot ou retrait)
- balance_after : nouveau solde apres transaction (champ "Nouveau solde")
- description : le texte descriptif complet sous le montant principal
```

## 6 types de modals Wave identifies

| Type | Description header | Icone | Champs specifiques | ID present |
|------|-------------------|-------|-------------------|------------|
| ENVOI_P2P | "A [nom] [tel]" | Avatar bleu | Montant recu, Frais, Nouveau solde | Oui |
| RECEPTION_P2P | "De [nom] [tel]" | Avatar bleu | Montant recu, Frais, Nouveau solde | Oui |
| PAIEMENT_MARCHAND | "Paiement [marchand]" | Panier orange | Frais, Nouveau solde | Oui |
| ACHAT_CARTE | "Achat chez [marchand]" | Carte violette | Solde carte, Marchand, Num carte | Oui |
| COFFRE_DEPOT | "Transfert vers coffre" | Coffre rose (+) | Solde principal, Solde coffre | Non |
| COFFRE_RETRAIT | "Transfert depuis coffre" | Coffre rose | Solde principal, Solde coffre | Non |

## Estimation de couts

### Par appel API (GPT-4o, batch de 5 images)
- Tokens image : 5 x 85 = 425 tokens input
- Prompt systeme : ~300 tokens input
- Reponse JSON : ~500 tokens output
- Cout : ~$0.004

### Par utilisateur
| Scenario | Appels API | Cout/jour | Cout/mois |
|----------|-----------|-----------|-----------|
| Premiere capture (30 tx) | 6 batches | $0.024 | one-time |
| Quotidien (~3 nouvelles tx) | 1 batch | $0.004 | ~$0.12 |
| Jour sans nouvelles | 0 | $0.00 | $0.00 |
| **Moyenne estimee** | | | **~$0.14** |

### Par nombre d'utilisateurs
| Utilisateurs | Cout/mois |
|-------------|-----------|
| 100 | ~$14 |
| 500 | ~$70 |
| 1000 | ~$140 |

## Gestion des erreurs

| Scenario | Strategie |
|----------|-----------|
| API Vision timeout | Retry backoff (config NETWORK: 4 attempts, 2-15s) |
| Reponse JSON invalide | JSON recovery (existant dans OpenAIService) |
| Screenshot noir/vide | Retry screenshot apres delay 1s |
| Navigation echoue | Retry backoff (config STANDARD) |
| Pas de reseau | Queue screenshots pour traitement ulterieur |
| Modal ne s'ouvre pas | Skip + log, passer a la suivante |
| Batch incomplet (< N reponses) | Re-envoyer images manquantes individuellement |

## Performance attendue

| Metrique | Actuel (Accessibility) | Nouveau (Vision) |
|----------|----------------------|-------------------|
| Temps par transaction | ~3-5s (modal open/close/parse) | ~0.3s (batch) |
| Temps pour 30 tx | ~90-150s | ~15-25s |
| Fiabilite extraction | ~70-80% | ~95-98% |
| Resistance changements UI | Fragile (regex + IDs) | Robuste (vision) |
| Cout | Gratuit | ~$0.14/mois/user |
| Mode offline | Oui | Non (API requise) |
