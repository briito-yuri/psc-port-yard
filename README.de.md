# PSC — Hafenplatz-Verwaltungssystem

[English](README.md) | [Português](README.pt.md) | **Deutsch** | [Français](README.fr.md)

Eine lokale Java-Webanwendung für Hafenterminal-Abläufe, Frachtplatzverwaltung, Schiffsstauung, Schiff-zu-Schiff-Umschlag und Rohstoffbewertung. Entwickelt in reinem Java (OpenJDK 27) mit nativem HTML, CSS und ES-Modulen ohne externe Laufzeitabhängigkeiten: Betriebsdaten werden in AES-256-GCM-verschlüsselten `.xlsx`-Arbeitsmappen lokal gespeichert, und Rohstoffpreise werden bei Bedarf über öffentliche APIs abgerufen.

## Vorschau

![Hafenübersicht im PSC-System mit vertäuten SVG-Schiffen, Containern und 90-%-Sicherheitslinie](docs/images/dashboard.png)
*Hafenübersicht mit SVG-Schiffen am Liegeplatz, 90-%-Sicherheitsgrenze, IMO-Gefahrgutkennzeichnung und API-Bewertung.*

![Frachthof-Ansicht mit direkter 90-%-Freigabe- und Sperranzeige pro Schiff](docs/images/patio.png)
*Frachthof mit unmittelbarer Prüfung pro Schiff (freigegeben oder durch die 90-%-Regel gesperrt) und Sammelverladung.*

![Finanz- und Fracht-Dashboard mit Tonnage-Ringdiagramm und Rohstoff-Balkendiagramm](docs/images/financial-dashboard.png)
*Finanz- und Volumen-Dashboard mit On-Demand-Rohstoffkursen, Tonnageverteilung und Bereichsfilter.*

## Warum ich dieses Projekt gebaut habe

Dieses Projekt entstand aus meiner praktischen Erfahrung in der Betriebs- und Logistikanalyse (Fagundes / Grupo VTF). Im realen Frachtbetrieb darf ein Gewichtsfehler oder ein fehlerhafter Datensatz keine Verladung auf halbem Weg abbrechen — jeder Vorgang braucht eine präventive Prüfung, bevor Ladung an Bord geht, sowie volle Nachvollziehbarkeit aller Schritte. Ich habe PSC entwickelt, um diese betriebliche Disziplin direkt im Code umzusetzen: mit atomarer Prüfung der 90%-Kapazitätsgrenze bei Einzel- und Stapelverladungen, einem lückenlosen Prüfprotokoll für jede Freigabe, Blockierung und Rückbuchung sowie einer lokalen Anwendung, die ohne externe Infrastruktur läuft.

## Funktionen

- **Schiffsstauung & 90%-Sicherheitsregel:** Echtzeit-Tragfähigkeitsprüfung (`AuditoriaPorto`) verhindert das Beladen oder Umladen oberhalb von 90% der maximalen Schiffskapazität. Unterstützt Einzelcontainer-Verladung sowie atomare Stapelverladung (`POST /api/operacoes/embarcar-lote`) mit Live-Tonnagevorschau.
- **Interaktive Hafenansichten:** SVG-gerenderte Schiffe an Betonkaianlagen mit mehrschichtigem Wasser, Wasserlinienschaum, Rumpf-Anpassung (dunkle Marinepalette und vertikale Heck-IDs), Wellcontainern im festen Maßstab `20 t/Einheit` (`CX-XXXX / C-1..C-N`), internen roten IMO-Gefahrgut-Rauten und einem im Wind schwingenden Portalkran für den Schiff-zu-Schiff-Umschlag.
- **Verschlüsselte `.xlsx`-Persistenz (ohne Datenbank):** Eine eigene OOXML-Engine in reinem Java (`MotorXlsx`) erstellt und pflegt `PatioPortuario.xlsx` (9 Blätter: `Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) sowie `Usuarios.xlsx` (2 Blätter: `Usuarios`, `Turnos`). Die Dateien werden auf der Festplatte mit `AES-256-GCM` + `PBKDF2` verschlüsselt, beim Login entsperrt und beim Logout oder Beenden wieder schreibgeschützt verschlüsselt.
- **Rohstoffkurse auf Abruf:** Ruft aktuelle Marktpreise nur für im Terminal registrierte Rohstoffe über öffentliche, schlüsselfreie Quellen ab (Yahoo Finance, AwesomeAPI `USD/BRL` und brasilianische Zentralbank PTAX/SGS), ergänzt durch einen persistenten TTL-Cache. Nicht katalogisierte Güter werden als `Keine automatische Notierung` markiert und erlauben manuelle Preise (`R$/t`) oder eigene Ticker.
- **Finanz- und Fracht-Dashboard:** Monochromes Layout mit KPI-Karten, Materialaufschlüsselung, Tonnage-Ringdiagramm, Bewertungs-Balkendiagramm und scrollbarer Bereichsleiste (`Kai / Platz` oben angeheftet, gefolgt von angelegten Schiffen) mit Ein-Klick-Filterung und Zurücksetzen beim zweiten Klick.
- **Personal, Schichten & zentrales Audit:** Bediener-Login gegen `Usuarios.xlsx` mit automatischer Schichtzuweisung, eigener Verwaltungsansicht für Personal und Schichten (`/api/funcionarios`, `/api/turnos`), chronologischem Prüfprotokoll, Frachtsuche und zentraler Schiffsabfertigung.
- **Responsives Frontend:** Mehrseitige Vanilla-Oberfläche mit einklappbarer Seitenleiste, mobilem Menü (`<= 900px` / `<= 768px` / `<= 520px`), 6-Tab-Leiste für Mobilgeräte und Unterstützung für `prefers-reduced-motion`.

## Technische Entscheidungen

- **Reines Java (OpenJDK 27) ohne externe Bibliotheken:** Kein Maven, Spring, Apache POI oder Jackson. HTTP-Server (`com.sun.net.httpserver.HttpServer`), Kursabfragen (`java.net.http.HttpClient`), Verschlüsselung (`javax.crypto`) und XML/ZIP-Verarbeitung nutzen ausschließlich die JDK-Standardbibliothek.
- **Isolierte Domänenschicht für API und CLI:** Sämtliche Platzregeln, Kapazitätsprüfungen und Audit-Zähler stecken in `GestorPatio` und `AuditoriaPorto` unter `Gerenciadoras/`. Sowohl der eingebettete Webserver (`Web.ServidorWebPorto`) als auch der eigenständige Terminal-Ablauf (`Main.java`) verwenden dieselbe Geschäftslogik.
- **Eigene OOXML-`.xlsx`-Engine + Festplattenverschlüsselung statt Datenbankserver:** `MotorXlsx` erzeugt `.xlsx`-Dateien direkt in Java und `CriptografiaPlanilha` schützt sie auf der Festplatte per `AES-256-GCM` und `PBKDF2`. So bleiben Betriebsdaten portabel ohne Datenbank-Setup, während CRUD-Zugriffe vor dem Login gesperrt bleiben.
- **Vanilla HTML5, CSS3 und ES-Module im Frontend:** 14 HTML-Seiten, 4 CSS-Dateien und 20 JS-Module laufen direkt im Browser ohne Bundler, Build-Schritt oder Framework-Overhead.

| Schicht | Technologie | Details |
| :--- | :--- | :--- |
| Backend | Java (OpenJDK 27) | 32 Klassen in `Objects`, `Gerenciadoras`, `Api`, `Dashboard`, `Persistencia`, `Logs` und `Web` |
| Externe Bibliotheken | Keine | Nur Standard-JDK-APIs (kein Maven, Spring, Apache POI oder Jackson) |
| HTTP-Server & API | `com.sun.net.httpserver.HttpServer` | Eingebetteter Server (`ServidorWebPorto`, Standardport `8080`) für statische Dateien und JSON-REST-Endpunkte |
| Kurs-Client | `java.net.http.HttpClient` | On-Demand-HTTP-Abfragen an Yahoo Finance, AwesomeAPI und BCB PTAX/SGS |
| Speicherung & Krypto | Natives OOXML `.xlsx` + `javax.crypto` | `MotorXlsx` + `CriptografiaPlanilha` (`AES-256-GCM`, `PBKDF2`, Arbeitsmappen-/Blattschutz) |
| Frontend | Vanilla HTML5, CSS3, ES-Module | 14 HTML-Seiten, 4 CSS-Dateien, 20 JS-Module (ohne Bundler oder Framework) |
| Logging | `LoggerPorto` | Thread-sichere ANSI-Konsolenausgabe und lokales Markdown-Audit-Protokoll |

## Projektstruktur

```text
psc-port-yard/
├── README.md
├── README.pt.md
├── README.de.md
├── README.fr.md
├── CHANGELOG.md
├── iniciar.sh                             # CLI-Starter (macOS / Linux)
├── Iniciar_PSC_Porto.command              # Doppelklick-Starter im Finder (macOS)
└── PatioPortuario/
    ├── dados/                             # Automatisch erzeugte verschlüsselte .xlsx-Dateien (git-ignoriert)
    ├── web/
    │   ├── index.html                     # Weiterleitung zum Login oder zur Hauptansicht
    │   ├── pages/                         # 13 betriebliche HTML-Seiten
    │   ├── css/                           # tokens.css, layout.css, components.css, maritime.css
    │   └── js/
    │       ├── core/                      # api.js, formatters.js, guard.js
    │       ├── components/                # shell.js, ship-svg.js, embark-modal.js, toast.js
    │       └── pages/                     # 13 seitenspezifische ES-Module
    └── src/
        ├── Main.java                      # Eigenständiger CLI-Ablauf und End-to-End-Prüfung
        ├── Objects/                       # Carga, Navio, NavioDespachado, Operador, TurnoOperacional, RegistroAuditoria, RegistroOperacao
        ├── Gerenciadoras/                 # AuditoriaPorto, GestorPatio, ServicoAutenticacao
        ├── Api/                           # CatalogoCommoditiesGratuitas, ClienteHttpCotacao, CotacaoMaterial, GerenciadorApisCotacao, ProvedorApi, UnidadePreco
        ├── Dashboard/                     # ResumoDashboard, ResumoEscopoCard, ResumoMaterial, ServicoDashboard
        ├── Persistencia/                  # ConfiguracaoPersistencia, CriptografiaPlanilha, MotorXlsx, RepositorioPatioXlsx, RepositorioUsuariosXlsx
        ├── Logs/                          # CategoriaLog, ConfiguracaoLog, EventoLog, LoggerPorto, NivelLog
        └── Web/                           # ServidorWebPorto
```

## Ausführen

### Voraussetzungen

- **OpenJDK 27** (nur Standardbibliothek, keine externen Abhängigkeiten herunterzuladen).

### Startskript (macOS / Linux)

```bash
./iniciar.sh
# Oder einen eigenen Port angeben:
./iniciar.sh 8085
```

Unter macOS lässt sich zusätzlich `Iniciar_PSC_Porto.command` per Doppelklick im Finder starten. Beide Skripte erkennen JDK 27, kompilieren alle Java-Quellen, wählen ab `8080` einen freien Port, öffnen den Browser und geben die Server-Logs im Terminal aus.

### Manuell kompilieren und starten (jedes Betriebssystem)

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

Anschließend `http://localhost:8080` im Browser öffnen.

Für den eigenständigen CLI-Ablauf:

```bash
java -cp PatioPortuario/out/production/PatioPortuario Main
```

### Standard-Zugangsdaten

Beim ersten Start legt das Backend die verschlüsselten Dateien `Usuarios.xlsx` und `PatioPortuario.xlsx` in `PatioPortuario/dados/` mit einem vorbelegten Bedienerkonto an:

| Feld | Wert |
| :--- | :--- |
| E-Mail / Mitarbeiter-ID | `operador.estiva@pscporto.com.br` (oder `PSC-001`) |
| Passwort | `porto2026` |

> Beende den Server mit `Ctrl+C` (oder über **Abmelden** in der Oberfläche), damit ausstehende Änderungen geschrieben und `PatioPortuario.xlsx` auf der Festplatte wieder verschlüsselt werden.

## Änderungsprotokoll

Siehe [CHANGELOG.md](CHANGELOG.md) für den vollständigen Versionsverlauf.
