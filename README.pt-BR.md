# PSC — Sistema de Gestão de Pátio Portuário

[English](README.md) | Português

Aplicação web para operações de terminal portuário, gestão de pátio de cargas, estiva de navios, transbordo entre embarcações e avaliação financeira de commodities.

Desenvolvida em Java puro (OpenJDK 27) e front-end em HTML, CSS e ES Modules sem dependências externas em tempo de execução. A persistência utiliza planilhas `.xlsx` criptografadas em disco com AES-256-GCM geradas diretamente pelo back-end (sem banco de dados externo), e as cotações de commodities são consultadas sob demanda em APIs públicas.

## Funcionalidades

- **Estiva de Navios e Regra de Segurança de 90%:** Validação em tempo real (`AuditoriaPorto`) que impede embarques ou transbordos acima de 90% da capacidade máxima de cada navio. Suporta embarque individual e embarque em lote atômico (`POST /api/operacoes/embarcar-lote`) com prévia de ocupação no convés.
- **Visualização Marítima Interativa:** Navios renderizados em SVG atracados em cais de concreto com água em camadas, espuma na linha d'água, personalização de casco (paleta naval escura e ID vertical na popa), contêineres corrugados em escala física fixa de `20 t/unidade` (`CX-XXXX / C-1..C-N`), losango vermelho interno para cargas perigosas (IMO) e guindaste de pórtico com balanço suave para transbordo entre navios.
- **Persistência em `.xlsx` Criptografado (Sem Banco de Dados):** Motor OOXML próprio em Java puro (`MotorXlsx`) que cria e mantém `PatioPortuario.xlsx` (9 abas: `Navios`, `Navios_Despachados`, `Cargas`, `Historico_Operacoes`, `APIs`, `Cotacoes_Cache`, `Auditoria`, `Metricas`, `Configuracoes`) e `Usuarios.xlsx` (2 abas: `Usuarios`, `Turnos`). Os arquivos ficam criptografados em disco com `AES-256-GCM` + `PBKDF2`, são destravados no login do operador e re-criptografados em modo somente leitura no logout ou encerramento do servidor.
- **APIs Públicas de Cotação Sob Demanda:** Consulta preços de mercado apenas para os materiais cadastrados no terminal usando fontes públicas sem chave (Yahoo Finance, AwesomeAPI `USD/BRL` e Banco Central PTAX/SGS), com cache TTL persistido. Itens fora do catálogo são marcados como `Sem cotação automática` e permitem informar preço manual (`R$/t`) ou ticker customizado.
- **Dashboard Financeiro e de Cargas:** Interface monocromática com cards de KPIs, tabela por material, gráfico de rosca (tonelagem), gráfico de colunas (valor em R$) e trilho rolável de escopos (`Cais / Pátio` fixo no topo seguido dos navios) com filtro toggle (1 clique isola o escopo, 2º clique restaura todos).
- **Equipe, Turnos e Auditoria Centralizada:** Login corporativo validado em `Usuarios.xlsx` com carregamento automático do turno do operador, tela dedicada de funcionários e escalas (`/api/funcionarios`, `/api/turnos`), extrato cronológico de auditoria, localizador de cargas e despacho centralizado de navios.
- **Interface Responsiva:** Front-end multi-página com barra lateral retrátil, menu drawer mobile (`<= 900px` / `<= 768px` / `<= 520px`), barra inferior de 6 abas e suporte a `prefers-reduced-motion`.

## Arquitetura e Tecnologias

| Camada | Tecnologia | Detalhes |
| :--- | :--- | :--- |
| Back-end | Java (OpenJDK 27) | 32 classes organizadas em `Objects`, `Gerenciadoras`, `Api`, `Dashboard`, `Persistencia`, `Logs` e `Web` |
| Bibliotecas Externas | Nenhuma | Apenas APIs padrão do JDK (sem Maven, Spring, Apache POI ou Jackson) |
| Servidor HTTP e API | `com.sun.net.httpserver.HttpServer` | Servidor embarcado (`ServidorWebPorto`, porta padrão `8080`) servindo arquivos estáticos e endpoints REST JSON |
| Cliente de Cotações | `java.net.http.HttpClient` | Consultas HTTP sob demanda ao Yahoo Finance, AwesomeAPI e BCB PTAX/SGS |
| Persistência e Criptografia | OOXML `.xlsx` nativo + `javax.crypto` | `MotorXlsx` + `CriptografiaPlanilha` (`AES-256-GCM`, `PBKDF2`, proteção de pasta/abas) |
| Front-end | HTML5, CSS3 e ES Modules puros | 14 páginas HTML, 4 folhas CSS e 20 módulos JS (sem bundler ou framework) |
| Logs | `LoggerPorto` | Saída colorida ANSI no terminal e log local em Markdown |

## Estrutura do Projeto

```text
Porto/
├── README.md
├── README.pt-BR.md
├── CHANGELOG.md
├── iniciar.sh                             # Script de inicialização via terminal (macOS / Linux)
├── Iniciar_PSC_Porto.command              # Atalho de duplo-clique no Finder (macOS)
└── PatioPortuario/
    ├── dados/                             # Planilhas .xlsx criptografadas geradas em execução (ignoradas no Git)
    ├── web/
    │   ├── index.html                     # Redireciona para o login ou tela principal
    │   ├── pages/                         # 13 páginas HTML operacionais
    │   ├── css/                           # tokens.css, layout.css, components.css, maritime.css
    │   └── js/
    │       ├── core/                      # api.js, formatters.js, guard.js
    │       ├── components/                # shell.js, ship-svg.js, embark-modal.js, toast.js
    │       └── pages/                     # 13 módulos ES dedicados por página
    └── src/
        ├── Main.java                      # Fluxo CLI completo para validação ponta a ponta
        ├── Objects/                       # Carga, Navio, NavioDespachado, Operador, TurnoOperacional, RegistroAuditoria, RegistroOperacao
        ├── Gerenciadoras/                 # AuditoriaPorto, GestorPatio, ServicoAutenticacao
        ├── Api/                           # CatalogoCommoditiesGratuitas, ClienteHttpCotacao, CotacaoMaterial, GerenciadorApisCotacao, ProvedorApi, UnidadePreco
        ├── Dashboard/                     # ResumoDashboard, ResumoEscopoCard, ResumoMaterial, ServicoDashboard
        ├── Persistencia/                  # ConfiguracaoPersistencia, CriptografiaPlanilha, MotorXlsx, RepositorioPatioXlsx, RepositorioUsuariosXlsx
        ├── Logs/                          # CategoriaLog, ConfiguracaoLog, EventoLog, LoggerPorto, NivelLog
        └── Web/                           # ServidorWebPorto
```

## Como Executar

### Pré-requisitos

- **OpenJDK 27** (utiliza apenas a biblioteca padrão do JDK, sem dependências externas).

### Executando pelos Scripts de Inicialização (macOS / Linux)

```bash
./iniciar.sh
# Ou especificando outra porta:
./iniciar.sh 8085
```

No macOS, também é possível abrir com duplo-clique em `Iniciar_PSC_Porto.command` pelo Finder. Ambos detectam o JDK 27, compilam os arquivos Java, escolhem uma porta livre a partir de `8080`, abrem o navegador e exibem os logs no terminal.

### Compilação e Execução Manual (Qualquer Sistema)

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

Em seguida, acesse `http://localhost:8080` no navegador.

Para executar o fluxo CLI independente:

```bash
java -cp PatioPortuario/out/production/PatioPortuario Main
```

### Credenciais Padrão de Acesso

Na primeira execução, o servidor gera automaticamente os arquivos criptografados `Usuarios.xlsx` e `PatioPortuario.xlsx` em `PatioPortuario/dados/` com o operador inicial cadastrado:

| Campo | Valor |
| :--- | :--- |
| E-mail / Matrícula | `operador.estiva@pscporto.com.br` (ou `PSC-001`) |
| Senha | `porto2026` |

> Encerre o servidor com `Ctrl+C` (ou clique em **Sair** na interface) para salvar as alterações pendentes e re-criptografar `PatioPortuario.xlsx` em disco.

## Histórico de Versões

Consulte [CHANGELOG.md](CHANGELOG.md) para ver todas as mudanças por versão.
