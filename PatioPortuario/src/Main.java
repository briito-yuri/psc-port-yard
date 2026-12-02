import Api.CotacaoMaterial;
import Api.GerenciadorApisCotacao;
import Api.ProvedorApi;
import Api.UnidadePreco;
import Dashboard.ResumoDashboard;
import Dashboard.ResumoEscopoCard;
import Dashboard.ResumoMaterial;
import Dashboard.ServicoDashboard;
import Gerenciadoras.AuditoriaPorto;
import Gerenciadoras.GestorPatio;
import Gerenciadoras.ServicoAutenticacao;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;
import Objects.Operador;
import Objects.RegistroAuditoria;
import Persistencia.RepositorioPatioXlsx;
import Persistencia.RepositorioUsuariosXlsx;

public class Main {
    public static void main(String[] args) {
        LoggerPorto.iniciarSessao("Execução CLI — Main.java");
        try {
        System.out.println("==========================================================================");
        System.out.println("PSC PORTO — TESTE COMPLETO DE PERSISTENCIA .XLSX PROTEGIDA POR SENHA");
        System.out.println("==========================================================================");

        // 1) Inicializacao: verifica se Usuarios.xlsx e PatioPortuario.xlsx existem (cria se nao existirem)
        ServicoAutenticacao auth = new ServicoAutenticacao();
        RepositorioUsuariosXlsx repoUsuarios = auth.getRepositorioUsuarios();
        RepositorioPatioXlsx repoPatio = auth.getRepositorioPatio();

        System.out.println("Planilha de Usuarios : " + repoUsuarios.getCaminhoArquivo()
                + " | Protegida em disco: " + repoUsuarios.estaProtegidaNoDisco());
        System.out.println("Planilha do Patio    : " + repoPatio.getCaminhoArquivo()
                + " | Travada em disco: " + repoPatio.estaTravadaNoDisco()
                + " | CRUD liberado: " + repoPatio.isDesbloqueada());

        // 2) Tentativa de CRUD ANTES do login -> deve ser BLOQUEADA!
        try {
            repoPatio.listarNaviosNaPlanilha();
            throw new AssertionError("ERRO: CRUD deveria estar bloqueado antes do login!");
        } catch (IllegalStateException bloqueioEsperado) {
            System.out.println("Bloqueio antes do login OK: " + bloqueioEsperado.getMessage());
        }

        // 3) Login consultando Usuarios.xlsx -> libera automaticamente PatioPortuario.xlsx para CRUD!
        boolean loginInvalido = auth.autenticar("operador.estiva@pscporto.com.br", "senha_errada", null);
        System.out.println("Tentativa com senha incorreta (deve falhar): " + loginInvalido);

        boolean logado = auth.autenticar(
                "operador.estiva@pscporto.com.br",
                "porto2026",
                "Pátio Principal — Terminal de Exportação (Turno A)"
        );
        System.out.println("Login operacional via Usuarios.xlsx: " + (logado ? auth.getOperadorLogado() : "FALHA"));
        System.out.println("Apos login -> Planilha travada em disco: " + repoPatio.estaTravadaNoDisco()
                + " | CRUD liberado: " + repoPatio.isDesbloqueada());

        // Cadastra um segundo operador na planilha Usuarios.xlsx (CRUD de usuarios)
        boolean novoOpCriado = auth.cadastrarOperador(new Operador(
                "PSC-002",
                "supervisor.patio@pscporto.com.br",
                "Supervisor de Pátio",
                "estiva2026",
                "Pátio Principal — Turno B",
                "SUPERVISOR"
        ));
        System.out.println("Cadastro de operador PSC-002 em Usuarios.xlsx: "
                + (novoOpCriado ? "CRIADO AGORA" : "JA EXISTIA")
                + " | Total usuarios na planilha: " + auth.listarOperadores().size());

        // 4) Operacoes de Patio, Navios, Personalizacao, Embarque, Transbordo e CRUD na planilha
        GestorPatio gp = new GestorPatio();
        GerenciadorApisCotacao apiManager = new GerenciadorApisCotacao();

        if (!repoPatio.listarNaviosNaPlanilha().isEmpty()) {
            System.out.println("\nDados ja existentes encontrados em PatioPortuario.xlsx! Carregando...");
            repoPatio.carregarEstadoCompleto(gp, apiManager);
        } else {
            System.out.println("\nPlanilha PatioPortuario.xlsx recem-criada (vazia). Populando operacao inicial...");
            gp.cadastrarNavio("Navio Azul", 1000, "#1E3A5F", "Berço 01");
            gp.cadastrarNavio("Navio Atlântico", 1000, "#1E4D45", "Berço 02");

            gp.cadastrarCarga("Soja lote", 20, false, "#0F766E", "Soja lote · Lote 01");
            gp.cadastrarCarga("Arroz beneficiado", 40, false, "#0F766E", "Arroz beneficiado");
            gp.cadastrarCarga("Minério de ferro", 912, true, "#1E293B", "Minério IMO");
            gp.cadastrarCarga("Soja granel", 545.21, false, "#1D4E89", "Soja granel");
            gp.cadastrarCarga("Carne bovina", 545.21, false, "#475569", "Carne refrigerada");
            gp.cadastrarCarga("Combustível naval", 150, true, "#1E293B", "Combustível IMO");
            gp.cadastrarCarga("Café em sacas", 85, false, "#1D4E89", "Café exportação");

            gp.carregarCargaNavio("NAV-1", "CX-1000");
            gp.carregarCargaNavio("NAV-1", "CX-1001");
            gp.carregarCargaNavio("NAV-1", "CX-1002"); // estoura 90% -> registra bloqueio
            gp.carregarCargaNavio("NAV-2", "CX-1003");
            gp.descarregarCargaNavio("NAV-1", "CX-1001");
            gp.transferirCargaNavio("NAV-1", "NAV-2", "CX-1000");
            gp.atualizarPesoCargaPatio("CX-1002", 800);
            gp.carregarCargaNavio("NAV-1", "CX-1002");
            gp.personalizarNavio("NAV-1", "Navio Azul", "#1E3A5F", "#3B82F6", true);

            ProvedorApi novaApi = apiManager.cadastrarApi(
                    "API Cotação AgroPortos BR",
                    "https://api.agroportos.com.br/v2/precos?moeda=BRL",
                    "pk_live_demo_token",
                    UnidadePreco.REAIS_POR_TONELADA,
                    "data.preco_tonelada_brl",
                    15
            );
            System.out.println("Nova API cadastrada: " + novaApi);

            // Salva estado completo no .xlsx
            repoPatio.salvarEstadoCompleto(gp, apiManager);
        }

        // Demonstracao direta de CRUD individual (CREATE -> UPDATE -> DELETE) na planilha .xlsx
        Navio navioTemp = new Navio("Navio Teste CRUD", 600, "#334155", "Berço 09");
        repoPatio.salvarOuAtualizarNavio(navioTemp);
        navioTemp.setNome("Navio Teste CRUD Editado");
        repoPatio.salvarOuAtualizarNavio(navioTemp);
        int totalComTemp = repoPatio.listarNaviosNaPlanilha().size();
        boolean deletado = repoPatio.excluirNavioNaPlanilha(navioTemp.getIdNavio());
        int totalAposDelete = repoPatio.listarNaviosNaPlanilha().size();
        System.out.printf("CRUD direto na planilha .xlsx -> Com temp: %d navios | Delete %s: %s | Apos delete: %d navios%n",
                totalComTemp, navioTemp.getIdNavio(), deletado, totalAposDelete);

        // 5) Dashboard Financeiro & Cargas
        ServicoDashboard dashboardService = new ServicoDashboard();
        ResumoDashboard dashGeral = dashboardService.gerarDashboard(gp, apiManager, ServicoDashboard.ESCOPO_TODOS);

        System.out.printf("""

                ==========================================================================
                DASHBOARD FINANCEIRO & CARGAS — %s
                --------------------------------------------------------------------------
                Valor Total no Terminal : R$ %,.2f  (%.2f t)
                Valor Embarcado (Navios): R$ %,.2f  (%.2f t)
                Valor no Cais (Pátio)   : R$ %,.2f  (%.2f t)
                Ticket Médio / Tonelada : R$ %,.2f / t
                ==========================================================================
                """,
                dashGeral.getStatusApiFormatado(),
                dashGeral.getValorTotalEscopoBrl(), dashGeral.getToneladasTotaisEscopo(),
                dashGeral.getValorEmbarcadoNaviosBrl(), dashGeral.getToneladasEmbarcadas(),
                dashGeral.getValorNoCaisBrl(), dashGeral.getToneladasNoCais(),
                dashGeral.getTicketMedioPorTonelada());

        System.out.println("--- CARDS DO TRILHO (CAIS FIXO NO TOPO + NAVIOS 1, 2, 3...) ---");
        System.out.println("  " + dashGeral.getCardCaisFixo());
        for (ResumoEscopoCard cardNavio : dashGeral.getCardsNaviosOrdenados()) {
            System.out.println("  " + cardNavio);
        }

        System.out.println("\n--- COTAÇÕES API (SOMENTE MATERIAIS CADASTRADOS) ---");
        for (CotacaoMaterial cot : dashGeral.getCotacoesApenasCadastrados()) {
            System.out.println("  " + cot);
        }

        // 6) LOGOUT: salva tudo em PatioPortuario.xlsx e TRAVA/CRIPTOGRAFA novamente no disco!
        auth.encerrarSessaoESalvar(gp, apiManager);
        System.out.println("\nApos LOGOUT -> Autenticado: " + auth.isAutenticado()
                + " | Planilha travada em disco: " + repoPatio.estaTravadaNoDisco()
                + " | CRUD liberado: " + repoPatio.isDesbloqueada());

        // 7) Tentar CRUD apos logout -> deve ser BLOQUEADO novamente!
        try {
            repoPatio.salvarEstadoCompleto(gp, apiManager);
            throw new AssertionError("ERRO: CRUD deveria estar bloqueado apos logout!");
        } catch (IllegalStateException bloqueioPosLogout) {
            System.out.println("Bloqueio pos-logout OK: " + bloqueioPosLogout.getMessage());
        }

        // 8) Novo login com o operador PSC-002 (da planilha Usuarios.xlsx) + recarga em instancia limpa!
        boolean logadoOp2 = auth.autenticar("PSC-002", "estiva2026", null);
        System.out.println("\nRe-login com PSC-002 via Usuarios.xlsx: " + (logadoOp2 ? auth.getOperadorLogado() : "FALHA"));

        GestorPatio gpRecarregado = new GestorPatio();
        GerenciadorApisCotacao apiRecarregada = new GerenciadorApisCotacao();
        AuditoriaPorto.limparEstado();
        repoPatio.carregarEstadoCompleto(gpRecarregado, apiRecarregada);

        System.out.println("Dados recarregados da PatioPortuario.xlsx em memoria limpa:");
        System.out.println("  Navios restaurados : " + gpRecarregado.listarNaviosOrdenados().size() + " -> " + gpRecarregado.listarNaviosOrdenados());
        System.out.println("  Cargas no patio    : " + gpRecarregado.listarCargasPatio().size());
        System.out.println("  Total cargas term. : " + gpRecarregado.listarTodasCargasDoTerminal().size());
        System.out.println("  APIs restauradas   : " + apiRecarregada.listarProvedores().size());
        System.out.println("  Eventos auditoria  : " + AuditoriaPorto.getExtratoAuditoria().size());

        // Trava novamente ao finalizar o programa
        auth.encerrarSessaoESalvar(gpRecarregado, apiRecarregada);
        System.out.println("Encerramento final -> PatioPortuario.xlsx travada no disco: " + repoPatio.estaTravadaNoDisco());
        } finally {
            LoggerPorto.finalizarSessao();
        }
    }
}
