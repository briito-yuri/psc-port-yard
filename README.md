# PSC — Port Yard Management System

**English** | [Português](README.pt.md) | [Deutsch](README.de.md) | [Français](README.fr.md)

A local Java web application for port terminal operations, cargo yard management, vessel stowage, ship-to-ship transshipment, and commodity valuation. Built with pure Java (OpenJDK 27) and vanilla HTML, CSS, and ES Modules with zero external runtime dependencies, it stores operational data in AES-256-GCM encrypted `.xlsx` workbooks directly on disk and fetches market commodity prices on demand from public APIs.

## Preview

![PSC Port Yard overview showing berthed SVG vessels, containers, and the 90% safety line](docs/images/dashboard.png)
*Port overview with live SVG vessels at berths, 90% safe capacity margin indicator, IMO hazmat markers, and API valuation.*

![Cargo yard view with live per-vessel 90% loading approval and block badges](docs/images/patio.png)
*Cargo yard showing live per-vessel eligibility checks (approved vs. blocked by the 90% rule) and batch loading controls.*

![Financial and cargo valuation dashboard with tonnage donut chart and commodity bar chart](docs/images/financial-dashboard.png)
*Financial and volumetric dashboard combining on-demand commodity quotes, tonnage breakdown, and scope filtering.*

## Why I built this

This project came out of my day-to-day experience in operational and logistics analysis (Fagundes / Grupo VTF). In real cargo operations, a weight mismatch or bad record cannot leave a loading sequence halfway through — every movement needs preventive validation before cargo ever touches the vessel, along with full traceability of what happened and why. I built PSC to translate that operational discipline into code: enforcing the 90% safe capacity rule atomically on single and batch loadings, keeping an explicit audit trail of every approval, block, and discharge reversal, and packaging everything as a self-contained local application that runs without external infrastructure.

## Features

- **Vessel Stowage & 90% Safety Rule:** Real-time deadweight validation (`AuditoriaPorto`) blocks loading or transshipping cargo above 90% of a vessel's maximum capacity. Supports both single-container loading and atomic batch loading (`POST /api/operacoes/embarcar-lote`) with live tonnage previews.
- **Interactive Maritime Views:** SVG-rendered vessels berthed at concrete quays with layered water, waterline foam, hull customization (dark naval palette and vertical stern IDs), corrugated containers on a fixed `20 t/unit` scale (`CX-XXXX / C-1..C-N`), internal red IMO hazardous cargo diamonds, and a wind-swaying gantry crane for ship-to-ship transshipment.
- **Encrypted `.xlsx` Persistence (No Database):** A custom pure-Java OOXML engine (`MotorXlsx`) creates and maintains `PatioPortuario.xlsx` (9 sheets: `Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) and `Usuarios.xlsx` (2 sheets: `Usuarios`, `Turnos`). Workbooks are encrypted on disk with `AES-256-GCM` + `PBKDF2`, unlocked on operator login, and re-encrypted in read-only mode on logout or shutdown.
- **On-Demand Commodity Quote APIs:** Fetches live market prices only for commodities currently registered in the terminal using public, key-free sources (Yahoo Finance, AwesomeAPI `USD/BRL`, and Central Bank of Brazil PTAX/SGS), backed by a persisted TTL cache. Uncataloged items are flagged as `No automatic quote` and support manual pricing (`R$/t`) or custom tickers.
- **Financial & Cargo Dashboard:** Monochrome layout with KPI cards, material breakdown table, tonnage donut chart, valuation bar chart, and a scrollable scope rail (`Quay / Yard` pinned at the top followed by berthed vessels) with one-click isolate / second-click reset filtering.
- **Staff, Shifts & Centralized Audit:** Operator login against `Usuarios.xlsx` with automatic shift assignment, dedicated staff/shift management console (`/api/funcionarios`, `/api/turnos`), chronological audit trail, cargo locator, and centralized vessel dispatch.
- **Responsive Interface:** Multi-page vanilla frontend with collapsible sidebar, mobile drawer (`<= 900px` / `<= 768px` / `<= 520px`), 6-tab mobile bottom bar, and `prefers-reduced-motion` support.

## Technical decisions

- **Pure Java (OpenJDK 27) with zero external libraries:** No Maven, Spring, Apache POI, or Jackson. HTTP serving (`com.sun.net.httpserver.HttpServer`), quote fetching (`java.net.http.HttpClient`), encryption (`javax.crypto`), and XML/ZIP packaging all rely strictly on the standard JDK.
- **Isolated domain shared by API and CLI:** All yard rules, capacity checks, and audit counters live in `GestorPatio` and `AuditoriaPorto` inside `Gerenciadoras/`. Both the embedded web server (`Web.ServidorWebPorto`) and the standalone CLI verification script (`Main.java`) call the exact same domain layer.
- **Native OOXML `.xlsx` + disk encryption instead of a database server:** `MotorXlsx` generates `.xlsx` spreadsheets directly from Java and `CriptografiaPlanilha` locks them on disk with `AES-256-GCM` and `PBKDF2`. Operators get portable files without provisioning a database, while CRUD remains blocked until authentication succeeds.
- **Vanilla HTML5, CSS3, and ES Modules on the frontend:** 14 HTML pages, 4 CSS stylesheets, and 20 JS modules run directly in the browser with no bundler, build step, or framework overhead.

| Layer | Technology | Details |
| :--- | :--- | :--- |
| Backend | Java (OpenJDK 27) | 32 classes across `Objects`, `Gerenciadoras`, `Api`, `Dashboard`, `Persistencia`, `Logs`, and `Web` |
| External Libraries | None | Standard JDK APIs only (no Maven, Spring, Apache POI, or Jackson) |
| HTTP Server & API | `com.sun.net.httpserver.HttpServer` | Embedded server (`ServidorWebPorto`, default port `8080`) serving static files and JSON REST endpoints |
| Quote Client | `java.net.http.HttpClient` | On-demand HTTP requests to Yahoo Finance, AwesomeAPI, and BCB PTAX/SGS |
| Storage & Crypto | Native OOXML `.xlsx` + `javax.crypto` | `MotorXlsx` + `CriptografiaPlanilha` (`AES-256-GCM`, `PBKDF2`, workbook/sheet protection) |
| Frontend | Vanilla HTML5, CSS3, ES Modules | 14 HTML pages, 4 CSS stylesheets, 20 JS modules (no bundler or framework) |
| Logging | `LoggerPorto` | Thread-safe ANSI console output and local Markdown audit log |

## Project structure

```text
psc-port-yard/
├── README.md
├── README.pt.md
├── README.de.md
├── README.fr.md
├── CHANGELOG.md
├── iniciar.sh                             # CLI launcher (macOS / Linux)
├── Iniciar_PSC_Porto.command              # Finder double-click launcher (macOS)
└── PatioPortuario/
    ├── dados/                             # Auto-generated encrypted .xlsx files (git-ignored)
    ├── web/
    │   ├── index.html                     # Redirects to login or main operational view
    │   ├── pages/                         # 13 operational HTML pages
    │   ├── css/                           # tokens.css, layout.css, components.css, maritime.css
    │   └── js/
    │       ├── core/                      # api.js, formatters.js, guard.js
    │       ├── components/                # shell.js, ship-svg.js, embark-modal.js, toast.js
    │       └── pages/                     # 13 page-specific ES modules
    └── src/
        ├── Main.java                      # Standalone CLI flow and end-to-end check
        ├── Objects/                       # Carga, Navio, NavioDespachado, Operador, TurnoOperacional, RegistroAuditoria, RegistroOperacao
        ├── Gerenciadoras/                 # AuditoriaPorto, GestorPatio, ServicoAutenticacao
        ├── Api/                           # CatalogoCommoditiesGratuitas, ClienteHttpCotacao, CotacaoMaterial, GerenciadorApisCotacao, ProvedorApi, UnidadePreco
        ├── Dashboard/                     # ResumoDashboard, ResumoEscopoCard, ResumoMaterial, ServicoDashboard
        ├── Persistencia/                  # ConfiguracaoPersistencia, CriptografiaPlanilha, MotorXlsx, RepositorioPatioXlsx, RepositorioUsuariosXlsx
        ├── Logs/                          # CategoriaLog, ConfiguracaoLog, EventoLog, LoggerPorto, NivelLog
        └── Web/                           # ServidorWebPorto
```

## How to run

### Prerequisites

- **OpenJDK 27** (standard library only, no external dependencies to download).

### Launcher script (macOS / Linux)

```bash
./iniciar.sh
# Or specify a custom port:
./iniciar.sh 8085
```

On macOS, you can also double-click `Iniciar_PSC_Porto.command` in Finder. Both launchers detect JDK 27, compile all Java sources, pick an available port starting at `8080`, open the browser, and stream server logs in the terminal.

### Manual compile and run (any OS)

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

Then open `http://localhost:8080` in your browser.

To run the standalone CLI scenario:

```bash
java -cp PatioPortuario/out/production/PatioPortuario Main
```

### Default login credentials

On first startup, the backend creates encrypted `Usuarios.xlsx` and `PatioPortuario.xlsx` files inside `PatioPortuario/dados/` with a seeded operator account:

| Field | Value |
| :--- | :--- |
| Email / Employee ID | `operador.estiva@pscporto.com.br` (or `PSC-001`) |
| Password | `porto2026` |

> Stop the server with `Ctrl+C` (or use **Logout** in the UI) so the backend flushes pending changes and re-encrypts `PatioPortuario.xlsx` on disk.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for the full release history.
