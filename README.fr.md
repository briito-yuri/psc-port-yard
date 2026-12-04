# PSC — Système de Gestion de Parc Portuaire

[English](README.md) | [Português](README.pt.md) | [Deutsch](README.de.md) | **Français**

Application web locale en Java dédiée aux opérations de terminal portuaire, à la gestion de parc de marchandises, à l'arrimage de navires, au transbordement navire-à-navire et à l'évaluation financière des matières premières. Écrite en Java pur (OpenJDK 27) avec HTML, CSS et modules ES natifs sans aucune dépendance externe à l'exécution, elle stocke les données opérationnelles dans des classeurs `.xlsx` chiffrés en AES-256-GCM sur disque et récupère les cours du marché à la demande via des API publiques.

## Aperçu

![Vue générale du port PSC avec navires SVG à quai, conteneurs et limite de sécurité à 90 %](docs/images/dashboard.png)
*Vue générale du port avec navires SVG à quai, limite réglementaire de 90 %, marqueurs de cargaison IMO et valorisation API.*

![Parc à conteneurs avec badges temps réel d'approbation et de blocage à 90 % par navire](docs/images/patio.png)
*Parc à conteneurs affichant la validation en direct par navire (approuvé ou bloqué par la règle des 90 %) et le chargement par lot.*

![Tableau de bord financier et cargaisons avec graphique en anneau et barres de valorisation](docs/images/financial-dashboard.png)
*Tableau de bord financier et volumétrique réunissant les cotations à la demande, la répartition en tonnes et le filtrage par périmètre.*

## Pourquoi j'ai construit ce projet

Ce projet est né de mon expérience concrète en analyse opérationnelle et logistique (Fagundes / Grupo VTF). Dans des opérations réelles de fret, une erreur de poids ou de saisie ne peut pas laisser un embarquement à moitié terminé — chaque mouvement exige une validation préventive avant que la cargaison n'atteigne le navire, ainsi qu'une traçabilité complète de ce qui s'est passé. J'ai conçu PSC pour traduire cette discipline métier en code : appliquer la règle de sécurité des 90 % de capacité de façon atomique sur les chargements unitaires et par lots, conserver un journal explicite de chaque validation, blocage et annulation de déchargement, et tout livrer dans une application locale autonome sans infrastructure externe.

## Fonctionnalités

- **Arrimage et règle de sécurité des 90 % :** Validation du port en lourd en temps réel (`AuditoriaPorto`) empêchant de charger ou transborder au-delà de 90 % de la capacité maximale d'un navire. Prend en charge le chargement unitaire et le chargement atomique par lot (`POST /api/operacoes/embarcar-lote`) avec aperçu en direct du tonnage.
- **Vues maritimes interactives :** Navires rendus en SVG à quai en béton avec couches d'eau, écume à la ligne de flottaison, personnalisation de coque (palette navale sombre et identifiants verticaux à la poupe), conteneurs ondulés à l'échelle fixe de `20 t/unité` (`CX-XXXX / C-1..C-N`), losanges rouges IMO pour matières dangereuses et portique oscillant au vent pour le transbordement navire-à-navire.
- **Persistance `.xlsx` chiffrée (sans base de données) :** Un moteur OOXML écrit en Java pur (`MotorXlsx`) crée et maintient `PatioPortuario.xlsx` (9 feuilles : `Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) et `Usuarios.xlsx` (2 feuilles : `Usuarios`, `Turnos`). Les classeurs sont chiffrés sur disque en `AES-256-GCM` + `PBKDF2`, déverrouillés à la connexion de l'opérateur et rechiffrés en lecture seule à la déconnexion ou à l'arrêt.
- **Cours de matières premières à la demande :** Interroge les prix du marché uniquement pour les marchandises enregistrées dans le terminal depuis des sources publiques sans clé (Yahoo Finance, AwesomeAPI `USD/BRL` et Banque centrale du Brésil PTAX/SGS), avec cache TTL persistant. Les articles hors catalogue affichent `Pas de cotation automatique` et acceptent un prix manuel (`R$/t`) ou un ticker personnalisé.
- **Tableau de bord financier et cargaison :** Mise en page monochrome avec cartes KPI, ventilation par matériau, graphique en anneau du tonnage, graphique en barres de valorisation et rail déroulant de périmètre (`Quai / Parc` épinglé en haut suivi des navires à quai) avec filtrage en un clic et réinitialisation au second clic.
- **Personnel, équipes et audit centralisé :** Connexion des opérateurs via `Usuarios.xlsx` avec attribution automatique de quart, console dédiée au personnel et aux quarts (`/api/funcionarios`, `/api/turnos`), piste d'audit chronologique, localisateur de cargaison et expédition centralisée des navires.
- **Interface responsive :** Frontend multipage en code natif avec barre latérale repliable, tiroir mobile (`<= 900px` / `<= 768px` / `<= 520px`), barre inférieure mobile à 6 onglets et prise en charge de `prefers-reduced-motion`.

## Décisions techniques

- **Java pur (OpenJDK 27) sans bibliothèque externe :** Pas de Maven, Spring, Apache POI ni Jackson. Serveur HTTP (`com.sun.net.httpserver.HttpServer`), client de cotations (`java.net.http.HttpClient`), chiffrement (`javax.crypto`) et empaquetage XML/ZIP reposent exclusivement sur le JDK standard.
- **Domaine métier isolé partagé entre API et CLI :** Toutes les règles de parc, contrôles de capacité et compteurs d'audit résident dans `GestorPatio` et `AuditoriaPorto` sous `Gerenciadoras/`. Le serveur web embarqué (`Web.ServidorWebPorto`) et le scénario terminal autonome (`Main.java`) exécutent exactement la même couche métier.
- **Moteur OOXML `.xlsx` natif + chiffrement disque plutôt qu'un serveur de base de données :** `MotorXlsx` génère les feuilles `.xlsx` directement en Java et `CriptografiaPlanilha` les verrouille sur disque avec `AES-256-GCM` et `PBKDF2`. Les opérateurs disposent de fichiers portables sans serveur SQL à maintenir, tout en bloquant le CRUD tant que l'authentification n'a pas réussi.
- **Frontend natif en HTML5, CSS3 et modules ES :** 14 pages HTML, 4 feuilles CSS et 20 modules JS s'exécutent directement dans le navigateur sans bundler, étape de build ni surcharge de framework.

| Couche | Technologie | Détails |
| :--- | :--- | :--- |
| Backend | Java (OpenJDK 27) | 32 classes réparties entre `Objects`, `Gerenciadoras`, `Api`, `Dashboard`, `Persistencia`, `Logs` et `Web` |
| Bibliothèques externes | Aucune | API standard du JDK uniquement (sans Maven, Spring, Apache POI ni Jackson) |
| Serveur HTTP et API | `com.sun.net.httpserver.HttpServer` | Serveur embarqué (`ServidorWebPorto`, port par défaut `8080`) servant fichiers statiques et routes REST JSON |
| Client de cotations | `java.net.http.HttpClient` | Requêtes HTTP à la demande vers Yahoo Finance, AwesomeAPI et BCB PTAX/SGS |
| Stockage et crypto | OOXML `.xlsx` natif + `javax.crypto` | `MotorXlsx` + `CriptografiaPlanilha` (`AES-256-GCM`, `PBKDF2`, protection classeur/feuilles) |
| Frontend | HTML5, CSS3, modules ES natifs | 14 pages HTML, 4 feuilles CSS, 20 modules JS (sans bundler ni framework) |
| Journalisation | `LoggerPorto` | Sortie console ANSI thread-safe et journal d'audit local en Markdown |

## Structure du projet

```text
psc-port-yard/
├── README.md
├── README.pt.md
├── README.de.md
├── README.fr.md
├── CHANGELOG.md
├── iniciar.sh                             # Lanceur CLI (macOS / Linux)
├── Iniciar_PSC_Porto.command              # Lanceur double-clic Finder (macOS)
└── PatioPortuario/
    ├── dados/                             # Fichiers .xlsx chiffrés générés automatiquement (ignorés par Git)
    ├── web/
    │   ├── index.html                     # Redirige vers la connexion ou la vue opérationnelle principale
    │   ├── pages/                         # 13 pages HTML opérationnelles
    │   ├── css/                           # tokens.css, layout.css, components.css, maritime.css
    │   └── js/
    │       ├── core/                      # api.js, formatters.js, guard.js
    │       ├── components/                # shell.js, ship-svg.js, embark-modal.js, toast.js
    │       └── pages/                     # 13 modules ES dédiés par page
    └── src/
        ├── Main.java                      # Scénario CLI autonome et vérification de bout en bout
        ├── Objects/                       # Carga, Navio, NavioDespachado, Operador, TurnoOperacional, RegistroAuditoria, RegistroOperacao
        ├── Gerenciadoras/                 # AuditoriaPorto, GestorPatio, ServicoAutenticacao
        ├── Api/                           # CatalogoCommoditiesGratuitas, ClienteHttpCotacao, CotacaoMaterial, GerenciadorApisCotacao, ProvedorApi, UnidadePreco
        ├── Dashboard/                     # ResumoDashboard, ResumoEscopoCard, ResumoMaterial, ServicoDashboard
        ├── Persistencia/                  # ConfiguracaoPersistencia, CriptografiaPlanilha, MotorXlsx, RepositorioPatioXlsx, RepositorioUsuariosXlsx
        ├── Logs/                          # CategoriaLog, ConfiguracaoLog, EventoLog, LoggerPorto, NivelLog
        └── Web/                           # ServidorWebPorto
```

## Comment exécuter

### Prérequis

- **OpenJDK 27** (bibliothèque standard uniquement, aucune dépendance externe à télécharger).

### Script de lancement (macOS / Linux)

```bash
./iniciar.sh
# Ou indiquer un port personnalisé :
./iniciar.sh 8085
```

Sur macOS, vous pouvez aussi double-cliquer sur `Iniciar_PSC_Porto.command` dans le Finder. Les deux lanceurs détectent JDK 27, compilent toutes les sources Java, sélectionnent un port libre à partir de `8080`, ouvrent le navigateur et affichent les logs du serveur dans le terminal.

### Compilation et exécution manuelles (tout OS)

```bash
mkdir -p PatioPortuario/out/production/PatioPortuario

javac -encoding UTF-8 -d PatioPortuario/out/production/PatioPortuario \
  PatioPortuario/src/Objects/*.java \
  PatioPortuario/src/Logs/*.java \
  PatioPortuario/src/Gerenciadoras/*.java \
  PatioPortuario/src/Api/*.java \
  PatioPortuario/src/Dashboard/*.java \
  PatioPortuario/src/Persistencia/*.java \
  PatioPortuario/src/Web/*.java \
  PatioPortuario/src/Main.java

java -cp PatioPortuario/out/production/PatioPortuario Web.ServidorWebPorto 8080
```

Ouvrez ensuite `http://localhost:8080` dans votre navigateur.

Pour exécuter le scénario CLI autonome :

```bash
java -cp PatioPortuario/out/production/PatioPortuario Main
```

### Identifiants de connexion par défaut

Au premier démarrage, le backend crée les fichiers chiffrés `Usuarios.xlsx` et `PatioPortuario.xlsx` dans `PatioPortuario/dados/` avec un compte opérateur prérempli :

| Champ | Valeur |
| :--- | :--- |
| E-mail / Matricule | `operador.estiva@pscporto.com.br` (ou `PSC-001`) |
| Mot de passe | `porto2026` |

> Arrêtez le serveur avec `Ctrl+C` (ou utilisez **Déconnexion** dans l'interface) afin que le backend enregistre les modifications en attente et rechiffre `PatioPortuario.xlsx` sur disque.

## Journal des modifications

Consultez [CHANGELOG.md](CHANGELOG.md) pour l'historique complet des versions.
