# Changelog

All notable changes to this project are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and uses [Semantic Versioning](https://semver.org/).

## [1.11.1]

### Changed
- Refined maritime floating animations (`ship-wave-bob` at `7.2s linear` with 9 sinusoidal keyframes, `water-foam-pulse` at `7.2s`, and `wavelet-drift` at `9.5s / 12s`) in `PatioPortuario/web/css/maritime.css`.
- Isolated cargo-settle animation inside `.ship-settle-layer` and removed `:hover` `animation-name` overrides so vessel floating never resets.
- Updated `ship-svg.js` and `conves.js` to patch deck slot previews in place instead of rebuilding the full `<svg>` on container selection.
- Added English and Portuguese README documentation (`README.md` and `README.pt-BR.md`) and repository `.gitignore`.

## [1.11.0]

### Added
- **Staff & Shift Management:** Added `TurnoOperacional.java`, expanded `Usuarios.xlsx` to 2 sheets (`Usuarios` and `Turnos`), added REST endpoints (`GET/POST/PUT/DELETE /api/funcionarios`, `GET/POST/DELETE /api/turnos`), and built `funcionarios.html` / `funcionarios.js` with safeguards against deleting the active user, the last active admin, or the last shift.
- **Atomic Batch Loading:** Added `POST /api/operacoes/embarcar-lote` and `GestorPatio.embarcarLoteCargas` along with multi-select support in `patio.js`, `conves.js`, and `embark-modal.js`. Validates the 90% deadweight limit across the whole batch before committing.
- **Manual Cargo Pricing & Custom Tickers:** Added `precoManualTonelada` and `tickerCustomizado` to `Carga.java`, migrating the `Cargas` sheet in `PatioPortuario.xlsx` to 10 columns and updating `cadastro-carga.js` and `personalizar-carga.js`.
- **Maritime Animations:** Added `ship-wave-bob`, `water-foam-pulse`, `wavelet-drift`, `ship-cargo-settle`, and `crane-sway` animations with `@media (prefers-reduced-motion: reduce)` fallback.

### Changed
- Applied `#F5C518` exclusively to active-selection indicator bars (sidebar left border, topbar bottom border, mobile tabbar top border, and selected batch markers) without using yellow text or icons.
- Centralized vessel dispatch exclusively in `auditoria.html` / `auditoria.js`, removing duplicate dispatch buttons from `principal` and `conves`.
- Aligned JSON contracts between `ServidorWebPorto.java` and `formatters.js` (`labelCompleto`/`descricaoCompleta`, `totalTurnos`, `semCotacaoAutomatica`, and bidirectional commodity code mapping).

### Fixed
- **Fixed Container Visual Scale:** Introduced `CONTAINER_UNIT_TONS = 20` in `ship-svg.js` with two-line container labels (`CX-XXXX` / `C-1..C-N`) so containers keep consistent physical proportions when transferred between vessels of very different capacities.
- **Uncataloged Commodity Handling:** Enforced strict catalog lookup in `ClienteHttpCotacao.java` and `GerenciadorApisCotacao.java` so unrecognized items return `No automatic quote` (`R$ 0.00/t`) instead of a guessed fallback price.
- **Mobile Responsiveness:** Fixed responsive breakpoints (`<= 900px`, `<= 768px`, `<= 520px`), added slide-out navigation drawer (`☰`), prevented horizontal overflow in tables and forms, and added safe bottom spacing for the 6-tab bar.

## [1.10.0]

### Added
- Created monochrome UI design system and ported all desktop and mobile views to `PatioPortuario/web/`.
- Added `embark-modal.js` (desktop modal and mobile bottom sheet) with live 90% stowage validation and a direct `Adjust weight` shortcut when blocked.
- Added collapsible sidebar (`«`/`»`) across operational screens (`shell.js`, `layout.css`).
- Added compact API status indicator in the topbar (`Online`, `Unstable`, `Offline`) and structured the yard summary strip into aligned table columns.

### Changed
- Unified the interface around a monochrome palette with muted accents (`#3F6B5C` for free margin / online status, `#435B73` for value aboard) while keeping dark naval hull colors and industrial container colors intact.
- Standardized top-level navigation order: `Principal`, `Pátio`, `Convés`, `Transbordo`, `Dashboard`, `Auditoria`.

### Removed
- Removed duplicate customization shortcuts from `Principal`, `Pátio`, and `Convés` (kept solely in dedicated sidebar screens) and removed redundant navigation buttons.

## [1.9.3]

### Changed
- Unified typography on `IBM Plex Sans` with `font-variant-numeric: tabular-nums` across UI mockups and web stylesheets.
- Switched primary interface buttons to charcoal/graphite (`#18181B` / `#3F3F46`) and moved dashboard charts to neutral grayscale gradients.

### Removed
- Removed legacy `Inter` + `PT Mono` font mix and bright blue (`#0A58CA`) button styles.

## [1.9.2]

### Added
- Expanded `PatioPortuario.xlsx` to 9 sheets (`Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) with automatic schema migration in `RepositorioPatioXlsx.java`.
- Added `NavioDespachado.java` and `RegistroOperacao.java` domain records.
- Added 3 public, key-free quote providers (`CatalogoCommoditiesGratuitas.java`, `ClienteHttpCotacao.java`, `GerenciadorApisCotacao.java`): Yahoo Finance + AwesomeAPI `USD/BRL`, AwesomeAPI FX + Brazilian index, and BCB PTAX/SGS Series 1, queried strictly on demand with TTL caching in `Cotacoes_Cache`.
- Exposed `resumoBaseExcel` summary metadata in `GET /api/sessao` and `GET /api/estado`.

### Changed
- Expanded `Usuarios.xlsx` to 7 columns by adding an `Ativo` status flag to `Operador.java` and `RepositorioUsuariosXlsx.java`.

## [1.9.1]

### Changed
- Expanded dashboard desktop and mobile layouts (`1440x1340` / `390x1440`) for better spacing and readability with a minimum `11px` type floor.

## [1.9.0]

### Added
- Replaced the single-file frontend prototype with a modular multi-page vanilla architecture (`index.html`, 12 pages in `web/pages/`, 4 stylesheets in `web/css/`, and ES modules split across `js/core/`, `js/components/`, and `js/pages/`).
- Added `iniciar.sh` and `Iniciar_PSC_Porto.command` launchers with automatic JDK 27 detection, compilation, free port selection (`8080+`), and browser launch.

### Removed
- Removed self-registration and manual shift selection from `login.html` / `login.js`; operators authenticate against `Usuarios.xlsx` and inherit their assigned shift automatically.

## [1.8.0]

### Added
- Added `Logs/` package (`LoggerPorto`, `NivelLog`, `CategoriaLog`, `EventoLog`, `ConfiguracaoLog`) with thread-safe ANSI terminal output and local Markdown log persistence.
- Added embedded pure-Java HTTP server (`Web/ServidorWebPorto.java`) using `com.sun.net.httpserver.HttpServer` to serve static web files and JSON REST APIs on port `8080`.
- Added initial responsive web frontend connected to `ServidorWebPorto`.

## [1.7.0]

### Added
- Added pure-Java OOXML persistence layer (`Persistencia/`): `MotorXlsx`, `CriptografiaPlanilha`, `ConfiguracaoPersistencia`, `RepositorioUsuariosXlsx`, and `RepositorioPatioXlsx`.
- Implemented automatic creation of `Usuarios.xlsx` (seeded with default operator `PSC-001`) and `PatioPortuario.xlsx` on startup.
- Bound workbook encryption (`AES-256-GCM` + `PBKDF2`, read-only on disk) to operator login/logout lifecycle in `ServicoAutenticacao`.

## [1.6.0]

### Added
- Added `Api/` package (`UnidadePreco`, `ProvedorApi`, `CotacaoMaterial`, `ClienteHttpCotacao`, `GerenciadorApisCotacao`) using `java.net.http.HttpClient`.
- Added `Dashboard/` package (`ResumoMaterial`, `ResumoEscopoCard`, `ResumoDashboard`, `ServicoDashboard`) with pinned quay card, ordered vessel list, chart breakdowns, and toggle scope filtering.
- Added `Operador`, `RegistroAuditoria`, and `ServicoAutenticacao`.

### Changed
- Extended `Carga`, `Navio`, `AuditoriaPorto`, and `GestorPatio` with vessel/container customization, side-effect-free stowage simulations, and chronological audit records.

## [1.5.0]

### Added
- Added full-width dashboard view with tonnage donut chart, monetary bar chart, scrollable vessel rail with `Quay / Yard` pinned at the top, and toggle scope filtering.
- Added dedicated quote APIs management screen (`APIs`).

## [1.4.0]

### Added
- Separated vessel and cargo creation/customization screens and introduced commodity valuation (`R$/t`, `R$/kg`) across operational views and the financial dashboard.

### Changed
- Standardized industrial dark container colors (`#1E293B`, `#1D4E89`, `#0F766E`, `#475569`) and dark naval hull palette (`#1E3A5F`, `#1E4D45`, `#334155`, `#7C2D2B`, `#20252E`, `#6E4A26`).

## [1.3.0]

### Added
- Added mobile web layouts (`390x844`), vertical stern IDs (`-90deg`), layered dock/water illustrations with waterline foam, and CSS gantry crane pendulum sway (`crane-sway`) for transshipment.

## [1.2.0]

### Added
- Initial UI/UX layout explorations defining berthed ship views, corrugated containers, and internal IMO hazard diamonds.

## [1.0.0]

### Added
- Initial pure-Java domain core: `Carga` (`CX-1000+`), `Navio` (`NAV-1+`), 90% deadweight safety rule in `AuditoriaPorto`, yard/stowage operations in `GestorPatio`, and CLI execution flow in `Main.java`.
