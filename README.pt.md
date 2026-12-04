# PSC — Sistema de Gestão de Pátio Portuário

[English](README.md) | **Português** | [Deutsch](README.de.md) | [Français](README.fr.md)

Aplicação web local em Java para operações de terminal portuário, controle de pátio de cargas, estiva de navios, transbordo entre embarcações e avaliação financeira de commodities. Construída em Java puro (OpenJDK 27) com HTML, CSS e ES Modules sem bibliotecas externas em tempo de execução, persiste os dados operacionais em planilhas `.xlsx` cifradas com AES-256-GCM diretamente em disco e busca cotações de mercado sob demanda em APIs públicas.

## Prévia

![Visão geral do PSC Porto com navios SVG atracados, contêineres e linha limite de 90%](docs/images/dashboard.png)
*Visão geral do porto com navios SVG nos berços, indicador da margem legal de 90%, marcação de carga IMO e valoração via API.*

![Pátio de cargas com selos em tempo real de aprovação e bloqueio pela regra de 90%](docs/images/patio.png)
*Pátio de cargas com validação imediata por navio (aprovado ou bloqueado pela regra de 90%) e seleção de embarque em lote.*

![Dashboard financeiro e de cargas com gráfico de rosca por tonelagem e barras por material](docs/images/financial-dashboard.png)
*Dashboard financeiro e volumétrico combinando cotações sob demanda, participação por tonelagem e filtro por escopo.*

## Por que eu fiz este projeto

Este projeto nasceu da minha vivência prática em análise operacional e logística (Fagundes / Grupo VTF). Na rotina real de movimentação de carga, um erro de peso ou cadastro não pode deixar um embarque pela metade — toda operação precisa de validação preventiva antes de a carga ir para o navio, além de rastreabilidade completa do que aconteceu e do porquê. Eu construí o PSC para levar essa disciplina operacional para o código: aplicando a regra dos 90% de capacidade segura de forma atômica em embarques unitários e em lote, mantendo histórico explícito de aprovações, bloqueios e estornos de descarga, e empacotando tudo como uma aplicação local autocontida que roda sem infraestrutura externa.

## Funcionalidades

- **Estiva de Navios e Regra dos 90%:** Validação de porte bruto em tempo real (`AuditoriaPorto`) que impede embarcar ou transbordar carga acima de 90% da capacidade máxima do navio. Suporta embarque unitário e embarque atômico em lote (`POST /api/operacoes/embarcar-lote`) com prévia de tonelagem ao vivo.
- **Visão Marítima Interativa:** Navios renderizados em SVG atracados em cais de concreto com camadas de água, espuma na linha d'água, personalização de casco (paleta naval escura e IDs verticais na popa), contêineres corrugados em escala fixa de `20 t/unidade` (`CX-XXXX / C-1..C-N`), losangos vermelhos IMO para carga perigosa e pórtico com balanço de vento para transbordo entre navios.
- **Persistência em `.xlsx` Cifrado (Sem Banco Externo):** Um motor OOXML próprio em Java puro (`MotorXlsx`) cria e mantém `PatioPortuario.xlsx` (9 abas: `Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) e `Usuarios.xlsx` (2 abas: `Usuarios`, `Turnos`). As planilhas ficam cifradas em disco com `AES-256-GCM` + `PBKDF2`, são desbloqueadas no login do operador e recifradas em modo somente leitura no logout ou encerramento.
- **Cotações de Commodities sob Demanda:** Consulta preços de mercado apenas para commodities cadastradas no terminal usando fontes públicas sem chave de API (Yahoo Finance, AwesomeAPI `USD/BRL` e Banco Central PTAX/SGS), com cache TTL persistido. Itens fora do catálogo recebem o aviso `Sem cotação automática` e aceitam preço manual (`R$/t`) ou ticker customizado.
- **Dashboard Financeiro e de Cargas:** Layout monocromático com cartões de KPI, tabela por material, gráfico de rosca por tonelagem, gráfico de barras por valor e trilho rolável de escopo (`Cais / Pátio` fixo no topo seguido dos navios atracados) com filtro de isolamento em um clique e reset no segundo clique.
- **Equipe, Turnos e Auditoria Centralizada:** Login de operadores via `Usuarios.xlsx` com vinculação automática de turno, console dedicado de funcionários e turnos (`/api/funcionarios`, `/api/turnos`), trilha cronológica de auditoria, localizador de carga e despacho centralizado de navios.
- **Interface Responsiva:** Frontend multipágina em código vanilla com barra lateral recolhível, menu mobile (`<= 900px` / `<= 768px` / `<= 520px`), barra inferior de 6 abas no celular e suporte a `prefers-reduced-motion`.

## Decisões técnicas

- **Java puro (OpenJDK 27) sem bibliotecas externas:** Sem Maven, Spring, Apache POI ou Jackson. Servidor HTTP (`com.sun.net.httpserver.HttpServer`), cliente de cotações (`java.net.http.HttpClient`), criptografia (`javax.crypto`) e empacotamento XML/ZIP usam exclusivamente a biblioteca padrão do JDK.
- **Domínio isolado compartilhado entre API e terminal:** Todas as regras de pátio, travas de capacidade e contadores de auditoria ficam em `GestorPatio` e `AuditoriaPorto` dentro de `Gerenciadoras/`. Tanto o servidor web embutido (`Web.ServidorWebPorto`) quanto o fluxo de verificação via terminal (`Main.java`) executam exatamente a mesma camada de domínio.
- **Motor OOXML `.xlsx` próprio + cifragem em disco no lugar de banco de dados:** `MotorXlsx` gera planilhas `.xlsx` direto do Java e `CriptografiaPlanilha` protege os arquivos em disco com `AES-256-GCM` e `PBKDF2`. Os operadores têm arquivos portáteis sem precisar subir servidor de banco, mantendo o CRUD bloqueado até a autenticação.
- **Frontend vanilla em HTML5, CSS3 e ES Modules:** 14 páginas HTML, 4 folhas CSS e 20 módulos JS rodam direto no navegador sem bundler, etapa de build ou overhead de framework.

| Camada | Tecnologia | Detalhes |
| :--- | :--- | :--- |
| Backend | Java (OpenJDK 27) | 32 classes distribuídas em `Objects`, `Gerenciadoras`, `Api`, `Dashboard`, `Persistencia`, `Logs` e `Web` |
| Bibliotecas externas | Nenhuma | Apenas APIs padrão do JDK (sem Maven, Spring, Apache POI ou Jackson) |
| Servidor HTTP e API | `com.sun.net.httpserver.HttpServer` | Servidor embutido (`ServidorWebPorto`, porta padrão `8080`) servindo arquivos estáticos e rotas REST JSON |
| Cliente de cotações | `java.net.http.HttpClient` | Requisições HTTP sob demanda para Yahoo Finance, AwesomeAPI e BCB PTAX/SGS |
| Armazenamento e criptografia | OOXML `.xlsx` nativo + `javax.crypto` | `MotorXlsx` + `CriptografiaPlanilha` (`AES-256-GCM`, `PBKDF2`, proteção de pasta/abas) |
| Frontend | HTML5, CSS3 e ES Modules puros | 14 páginas HTML, 4 arquivos CSS, 20 módulos JS (sem bundler ou framework) |
| Logs | `LoggerPorto` | Saída ANSI thread-safe no console e log local de auditoria em Markdown |

## Estrutura do projeto

```text
psc-port-yard/
├── README.md
├── README.pt.md
├── README.de.md
├── README.fr.md
├── CHANGELOG.md
├── iniciar.sh                             # Inicializador CLI (macOS / Linux)
├── Iniciar_PSC_Porto.command              # Atalho de duplo clique no Finder (macOS)
└── PatioPortuario/
    ├── dados/                             # Arquivos .xlsx cifrados gerados automaticamente (fora do Git)
    ├── web/
    │   ├── index.html                     # Redireciona para o login ou visão operacional principal
    │   ├── pages/                         # 13 páginas HTML operacionais
    │   ├── css/                           # tokens.css, layout.css, components.css, maritime.css
    │   └── js/
    │       ├── core/                      # api.js, formatters.js, guard.js
    │       ├── components/                # shell.js, ship-svg.js, embark-modal.js, toast.js
    │       └── pages/                     # 13 módulos ES específicos por página
    └── src/
        ├── Main.java                      # Fluxo CLI independente e verificação ponta a ponta
        ├── Objects/                       # Carga, Navio, NavioDespachado, Operador, TurnoOperacional, RegistroAuditoria, RegistroOperacao
        ├── Gerenciadoras/                 # AuditoriaPorto, GestorPatio, ServicoAutenticacao
        ├── Api/                           # CatalogoCommoditiesGratuitas, ClienteHttpCotacao, CotacaoMaterial, GerenciadorApisCotacao, ProvedorApi, UnidadePreco
        ├── Dashboard/                     # ResumoDashboard, ResumoEscopoCard, ResumoMaterial, ServicoDashboard
        ├── Persistencia/                  # ConfiguracaoPersistencia, CriptografiaPlanilha, MotorXlsx, RepositorioPatioXlsx, RepositorioUsuariosXlsx
        ├── Logs/                          # CategoriaLog, ConfiguracaoLog, EventoLog, LoggerPorto, NivelLog
        └── Web/                           # ServidorWebPorto
```

## Como executar

### Pré-requisitos

- **OpenJDK 27** (apenas biblioteca padrão, sem dependências externas para baixar).

### Script inicializador (macOS / Linux)

```bash
./iniciar.sh
# Ou informe uma porta personalizada:
./iniciar.sh 8085
```

No macOS, também é possível dar duplo clique em `Iniciar_PSC_Porto.command` pelo Finder. Ambos detectam o JDK 27, compilam todas as fontes Java, escolhem uma porta livre a partir da `8080`, abrem o navegador e exibem os logs do servidor no terminal.

### Compilação e execução manual (qualquer sistema)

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

Depois acesse `http://localhost:8080` no navegador.

Para executar o cenário independente de terminal:

```bash
java -cp PatioPortuario/out/production/PatioPortuario Main
```

### Credenciais padrão de login

Na primeira inicialização, o backend cria os arquivos cifrados `Usuarios.xlsx` e `PatioPortuario.xlsx` em `PatioPortuario/dados/` com um operador inicial cadastrado:

| Campo | Valor |
| :--- | :--- |
| E-mail / Matrícula | `operador.estiva@pscporto.com.br` (ou `PSC-001`) |
| Senha | `porto2026` |

> Encerre o servidor com `Ctrl+C` (ou use **Sair** na interface) para que o backend salve as alterações pendentes e recifre `PatioPortuario.xlsx` em disco.

## Histórico de alterações

Consulte [CHANGELOG.md](CHANGELOG.md) para ver o histórico completo de versões.
