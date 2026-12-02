package Web;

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
import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;
import Objects.NavioDespachado;
import Objects.Operador;
import Objects.RegistroAuditoria;
import Objects.RegistroOperacao;
import Objects.TurnoOperacional;
import Persistencia.RepositorioPatioXlsx;
import Persistencia.RepositorioUsuariosXlsx;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Servidor HTTP leve em Java puro (com.sun.net.httpserver.HttpServer)
 * que serve o front-end responsivo em PatioPortuario/web/ e expoe a API REST JSON
 * conectada ao back-end real (ServicoAutenticacao, GestorPatio, AuditoriaPorto,
 * GerenciadorApisCotacao, ServicoDashboard e planilhas .xlsx protegidas por senha).
 */
public class ServidorWebPorto {

    private static final int PORTA_PADRAO = 8080;
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final Object lock = new Object();
    private final Path webRoot;
    private final ServicoAutenticacao auth;
    private final GestorPatio gestor;
    private final GerenciadorApisCotacao apiManager;
    private final ServicoDashboard servicoDashboard;

    public ServidorWebPorto() {
        this.webRoot = resolverDiretorioWeb();
        this.auth = new ServicoAutenticacao();
        this.gestor = new GestorPatio();
        this.apiManager = new GerenciadorApisCotacao();
        this.servicoDashboard = new ServicoDashboard();
    }

    public static void main(String[] args) throws IOException {
        int porta = PORTA_PADRAO;
        if (args != null && args.length > 0 && args[0] != null && !args[0].isBlank()) {
            try {
                porta = Integer.parseInt(args[0].trim());
            } catch (NumberFormatException ignored) {
                porta = PORTA_PADRAO;
            }
        }
        LoggerPorto.iniciarSessao("Servidor Web HTTP — Porta " + porta);
        ServidorWebPorto app = new ServidorWebPorto();
        app.iniciar(porta);
    }

    public void iniciar(int porta) throws IOException {
        if (LoggerPorto.getNumeroSessaoAtual() <= 0) {
            LoggerPorto.iniciarSessao("Servidor Web HTTP — Porta " + porta);
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(porta), 0);
        server.createContext("/api/", this::handleApi);
        server.createContext("/", this::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(8));

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            synchronized (lock) {
                if (auth.isAutenticado()) {
                    try {
                        auth.encerrarSessaoESalvar(gestor, apiManager);
                        LoggerPorto.seguranca(CategoriaLog.WEB, "ServidorWebPorto",
                                "Encerramento seguro do servidor web",
                                "Estado salvo e PatioPortuario.xlsx travada no shutdown");
                    } catch (Exception e) {
                        LoggerPorto.erro(CategoriaLog.WEB, "ServidorWebPorto",
                                "Erro ao travar planilha no shutdown", e.getMessage());
                    }
                }
            }
            server.stop(0);
            LoggerPorto.finalizarSessao();
        }));

        server.start();
        LoggerPorto.sucesso(CategoriaLog.WEB, "ServidorWebPorto",
                "Servidor Web HTTP iniciado",
                "URL: http://localhost:" + porta + " · Pasta web: " + webRoot.toAbsolutePath());
        System.out.println("=======================================================================");
        System.out.println("  PSC — Sistema de Gestao de Patio Portuario (Servidor Web Java)");
        System.out.println("=======================================================================");
        System.out.println("  URL Front-end   : http://localhost:" + porta);
        System.out.println("  Pasta estatica  : " + webRoot.toAbsolutePath());
        System.out.println("  Usuarios.xlsx   : " + auth.getRepositorioUsuarios().getCaminhoArquivo());
        System.out.println("  PatioPort.xlsx  : " + auth.getRepositorioPatio().getCaminhoArquivo());
        System.out.println("  Login padrao    : operador.estiva@pscporto.com.br / porto2026");
        System.out.println("=======================================================================");
    }

    private static Path resolverDiretorioWeb() {
        Path atual = Paths.get("").toAbsolutePath().normalize();
        Path subprojeto = atual.resolve("PatioPortuario").resolve("web");
        if (Files.isDirectory(subprojeto)) {
            return subprojeto;
        }
        Path local = atual.resolve("web");
        if (Files.isDirectory(local)) {
            return local;
        }
        return subprojeto;
    }

    // ==================== ROTEAMENTO API REST ====================

    private void handleApi(HttpExchange ex) throws IOException {
        aplicarHeadersCors(ex);
        String metodo = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        if ("OPTIONS".equals(metodo)) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }

        String path = ex.getRequestURI().getPath();
        if (path.endsWith("/") && path.length() > 1) {
            path = path.substring(0, path.length() - 1);
        }

        try {
            if (!"GET".equals(metodo)) {
                LoggerPorto.info(CategoriaLog.WEB, "ServidorWebPorto",
                        "Requisição HTTP " + metodo + " " + path,
                        "Origem: " + ex.getRemoteAddress().getAddress().getHostAddress());
            }
            synchronized (lock) {
                // ---- Sessao & Autenticacao ----
                if ("GET".equals(metodo) && "/api/sessao".equals(path)) {
                    enviarJson(ex, 200, jsonSessao());
                    return;
                }
                if ("POST".equals(metodo) && "/api/auth/login".equals(path)) {
                    tratarLogin(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/auth/registrar".equals(path)) {
                    tratarRegistrarOperador(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/auth/logout".equals(path)) {
                    tratarLogout(ex);
                    return;
                }

                // ---- Exige sessao autenticada (planilha destravada) para rotas operacionais ----
                if (!auth.isAutenticado()) {
                    LoggerPorto.seguranca(CategoriaLog.WEB, "ServidorWebPorto",
                            "Acesso HTTP bloqueado (401 — sem autenticação)",
                            metodo + " " + path + " · Planilha PatioPortuario.xlsx travada", false);
                    enviarErro(ex, 401, "Sessao nao autenticada. Faca login para destravar PatioPortuario.xlsx.");
                    return;
                }

                // ---- Estado geral & Dashboard ----
                if ("GET".equals(metodo) && "/api/estado".equals(path)) {
                    apiManager.sincronizarApenasCargasCadastradas(gestor);
                    if (apiManager.getUltimasConsultasHttp() > 0) {
                        salvarPlanilha();
                    }
                    enviarJson(ex, 200, jsonEstadoCompleto());
                    return;
                }
                if ("GET".equals(metodo) && "/api/dashboard".equals(path)) {
                    Map<String, String> query = parseQueryParams(ex.getRequestURI().getRawQuery());
                    String escopo = query.getOrDefault("escopo", ServicoDashboard.ESCOPO_TODOS);
                    ResumoDashboard dash = servicoDashboard.gerarDashboard(gestor, apiManager, escopo);
                    if (apiManager.getUltimasConsultasHttp() > 0) {
                        salvarPlanilha();
                    }
                    enviarJson(ex, 200, jsonDashboard(dash));
                    return;
                }

                // ---- Navios ----
                if ("POST".equals(metodo) && "/api/navios".equals(path)) {
                    tratarCadastrarNavio(ex);
                    return;
                }
                if ("PUT".equals(metodo) && path.startsWith("/api/navios/") && path.endsWith("/personalizar")) {
                    String idNavio = extrairSegmento(path, "/api/navios/", "/personalizar");
                    tratarPersonalizarNavio(ex, idNavio);
                    return;
                }
                if ("POST".equals(metodo) && path.startsWith("/api/navios/") && path.endsWith("/despachar")) {
                    String idNavio = extrairSegmento(path, "/api/navios/", "/despachar");
                    tratarDespacharNavio(ex, idNavio);
                    return;
                }
                if ("DELETE".equals(metodo) && path.startsWith("/api/navios/")) {
                    String idNavio = decodificarUrl(path.substring("/api/navios/".length()));
                    tratarRemoverNavioVazio(ex, idNavio);
                    return;
                }

                // ---- Cargas ----
                if ("POST".equals(metodo) && "/api/cargas".equals(path)) {
                    tratarCadastrarCarga(ex);
                    return;
                }
                if ("PUT".equals(metodo) && path.startsWith("/api/cargas/") && path.endsWith("/personalizar")) {
                    String idCarga = extrairSegmento(path, "/api/cargas/", "/personalizar");
                    tratarPersonalizarCarga(ex, idCarga);
                    return;
                }
                if ("DELETE".equals(metodo) && path.startsWith("/api/cargas/")) {
                    String idCarga = decodificarUrl(path.substring("/api/cargas/".length()));
                    tratarRemoverCarga(ex, idCarga);
                    return;
                }

                // ---- Operacoes (Embarque / Embarque em Lote / Descarga / Transbordo) ----
                if ("POST".equals(metodo) && "/api/operacoes/embarcar".equals(path)) {
                    tratarEmbarcar(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/operacoes/embarcar-lote".equals(path)) {
                    tratarEmbarcarLote(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/operacoes/descarregar".equals(path)) {
                    tratarDescarregar(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/operacoes/transbordo".equals(path)) {
                    tratarTransbordo(ex);
                    return;
                }

                // ---- Funcionarios & Turnos (Usuarios.xlsx — 2 abas: Usuarios + Turnos) ----
                if ("GET".equals(metodo) && "/api/funcionarios".equals(path)) {
                    tratarListarFuncionarios(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/funcionarios".equals(path)) {
                    tratarCadastrarFuncionario(ex);
                    return;
                }
                if ("PUT".equals(metodo) && path.startsWith("/api/funcionarios/")) {
                    String matricula = decodificarUrl(path.substring("/api/funcionarios/".length()));
                    tratarAtualizarFuncionario(ex, matricula);
                    return;
                }
                if ("DELETE".equals(metodo) && path.startsWith("/api/funcionarios/")) {
                    String matricula = decodificarUrl(path.substring("/api/funcionarios/".length()));
                    tratarRemoverFuncionario(ex, matricula);
                    return;
                }
                if ("GET".equals(metodo) && "/api/turnos".equals(path)) {
                    tratarListarTurnos(ex);
                    return;
                }
                if ("POST".equals(metodo) && "/api/turnos".equals(path)) {
                    tratarCadastrarTurno(ex);
                    return;
                }
                if ("DELETE".equals(metodo) && path.startsWith("/api/turnos/")) {
                    String idTurno = decodificarUrl(path.substring("/api/turnos/".length()));
                    tratarRemoverTurno(ex, idTurno);
                    return;
                }

                // ---- APIs de Cotacao ----
                if ("GET".equals(metodo) && "/api/apis".equals(path)) {
                    apiManager.sincronizarApenasCargasCadastradas(gestor);
                    if (apiManager.getUltimasConsultasHttp() > 0) {
                        salvarPlanilha();
                    }
                    enviarJson(ex, 200, jsonListaApis());
                    return;
                }
                if ("POST".equals(metodo) && "/api/apis".equals(path)) {
                    tratarCadastrarApi(ex);
                    return;
                }
                if ("POST".equals(metodo) && path.startsWith("/api/apis/") && path.endsWith("/ativar")) {
                    String idApi = extrairSegmento(path, "/api/apis/", "/ativar");
                    tratarAtivarApi(ex, idApi);
                    return;
                }
                if ("POST".equals(metodo) && path.startsWith("/api/apis/") && path.endsWith("/testar")) {
                    String idApi = extrairSegmento(path, "/api/apis/", "/testar");
                    tratarTestarApi(ex, idApi);
                    return;
                }
                if ("DELETE".equals(metodo) && path.startsWith("/api/apis/")) {
                    String idApi = decodificarUrl(path.substring("/api/apis/".length()));
                    tratarRemoverApi(ex, idApi);
                    return;
                }

                LoggerPorto.alerta(CategoriaLog.WEB, "ServidorWebPorto",
                        "Endpoint REST não encontrado (404)", metodo + " " + path);
                enviarErro(ex, 404, "Endpoint nao encontrado: " + metodo + " " + path);
            }
        } catch (IllegalStateException ise) {
            LoggerPorto.seguranca(CategoriaLog.WEB, "ServidorWebPorto",
                    "Operação HTTP recusada — planilha travada (423)",
                    metodo + " " + path + " · " + ise.getMessage(), false);
            enviarErro(ex, 423, ise.getMessage());
        } catch (IllegalArgumentException iae) {
            LoggerPorto.alerta(CategoriaLog.WEB, "ServidorWebPorto",
                    "Requisição HTTP inválida (400)", metodo + " " + path + " · " + iae.getMessage());
            enviarErro(ex, 400, iae.getMessage());
        } catch (Exception e) {
            LoggerPorto.erro(CategoriaLog.WEB, "ServidorWebPorto",
                    "Erro interno HTTP (500)", metodo + " " + path + " · " + e.getMessage());
            enviarErro(ex, 500, "Erro interno no servidor: " + e.getMessage());
        }
    }

    // ==================== HANDLERS DE NEGOCIO ====================

    private void tratarLogin(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String login = str(body, "login");
        if (login.isBlank()) login = str(body, "email");
        if (login.isBlank()) login = str(body, "matricula");
        String senha = str(body, "senha");

        if (login.isBlank() || senha.isBlank()) {
            enviarErro(ex, 400, "Informe e-mail/matricula e senha para autenticar.");
            return;
        }

        // Se ja havia sessao aberta, salva antes de trocar operador
        if (auth.isAutenticado()) {
            auth.encerrarSessaoESalvar(gestor, apiManager);
        }

        // Autentica usando o turno oficialmente atribuido ao operador em Usuarios.xlsx
        boolean ok = auth.autenticar(login, senha);
        if (!ok) {
            enviarErro(ex, 401, "Credenciais invalidas. Verifique e-mail/matricula e senha em Usuarios.xlsx.");
            return;
        }

        RepositorioPatioXlsx repoPatio = auth.getRepositorioPatio();
        boolean temDadosSalvos = !repoPatio.listarNaviosNaPlanilha().isEmpty()
                || !repoPatio.listarCargasNaPlanilha().isEmpty();

        if (temDadosSalvos) {
            repoPatio.carregarEstadoCompleto(gestor, apiManager);
            Operador op = auth.getOperadorLogado();
            if (op != null) {
                AuditoriaPorto.registrarEventoSistema(
                        "LOGIN",
                        "Sessao web iniciada: " + op.getNome() + " (" + op.getMatricula() + ")",
                        "ativo"
                );
            }
            apiManager.sincronizarApenasCargasCadastradas(gestor);
            repoPatio.salvarEstadoCompleto(gestor, apiManager);
        } else {
            popularOperacaoInicialDemo();
            apiManager.sincronizarApenasCargasCadastradas(gestor);
            repoPatio.salvarEstadoCompleto(gestor, apiManager);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("{\"ok\":true,\"mensagem\":\"Login aprovado e PatioPortuario.xlsx liberada para operacao.\",");
        sb.append("\"sessao\":").append(jsonSessao()).append(",");
        sb.append("\"estado\":").append(jsonEstadoCompleto()).append("}");
        enviarJson(ex, 200, sb.toString());
    }

    private void tratarRegistrarOperador(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String matricula = str(body, "matricula");
        String email = str(body, "email");
        String nome = str(body, "nome");
        String senha = str(body, "senha");
        String patioTurno = str(body, "patioTurno");
        String perfil = str(body, "perfil");

        if (matricula.isBlank() || email.isBlank() || nome.isBlank() || senha.isBlank()) {
            enviarErro(ex, 400, "Preencha matricula, nome, e-mail e senha.");
            return;
        }
        if (patioTurno.isBlank()) {
            patioTurno = "Patio Principal — Terminal de Exportacao (Turno A)";
        }
        if (perfil.isBlank()) {
            perfil = "OPERADOR";
        }

        Operador novo = new Operador(matricula.trim().toUpperCase(Locale.ROOT), email.trim(), nome.trim(), senha, patioTurno, perfil);
        boolean criado = auth.cadastrarOperador(novo);
        if (!criado) {
            enviarErro(ex, 409, "Ja existe um operador cadastrado com esta matricula ou e-mail em Usuarios.xlsx.");
            return;
        }

        enviarJson(ex, 201, "{\"ok\":true,\"mensagem\":\"Operador " + esc(novo.getMatricula())
                + " cadastrado em Usuarios.xlsx. Ja pode efetuar login.\",\"operador\":" + jsonOperador(novo) + "}");
    }

    private void tratarLogout(HttpExchange ex) throws IOException {
        if (auth.isAutenticado()) {
            auth.encerrarSessaoESalvar(gestor, apiManager);
        }
        gestor.restaurarEstado(List.of(), List.of());
        AuditoriaPorto.limparEstado();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Estado salvo e PatioPortuario.xlsx travada com criptografia no disco.\",\"sessao\":"
                + jsonSessao() + "}");
    }

    private void popularOperacaoInicialDemo() {
        gestor.restaurarEstado(List.of(), List.of());
        // Navios oficiais V9 (paleta naval escura, sem rosa!)
        gestor.cadastrarNavio("Navio Azul", 1000, "#1E3A5F", "Berço 01");
        gestor.cadastrarNavio("Navio Atlântico", 1000, "#1E4D45", "Berço 02");

        // Cargas iniciais V9 (cores industriais escuras oficiais)
        gestor.cadastrarCarga("Soja lote", 20, false, "#0F766E", "Soja lote · Lote 01");
        gestor.cadastrarCarga("Arroz beneficiado", 40, false, "#0F766E", "Arroz beneficiado");
        gestor.cadastrarCarga("Minério de ferro", 800, true, "#1E293B", "Minério IMO");
        gestor.cadastrarCarga("Soja granel", 545.21, false, "#1D4E89", "Soja granel");
        gestor.cadastrarCarga("Carne bovina", 545.21, false, "#475569", "Carne refrigerada");
        gestor.cadastrarCarga("Combustível naval", 150, true, "#1E293B", "Combustível IMO");
        gestor.cadastrarCarga("Café em sacas", 85, false, "#1D4E89", "Café exportação");

        // Estado operacional fiel ao V9:
        // NAV-1 com Minério de ferro (800 t -> R$ 464.000,00)
        // NAV-2 com Soja lote (20 t) + Soja granel (545.21 t) -> 565.21 t (R$ 1.215.201,50)
        // Cais com Arroz (40 t), Carne bovina (545.21 t), Combustível (150 t), Café (85 t) -> 820.21 t (R$ 14.649.704,00)
        gestor.carregarCargaNavio("NAV-1", "CX-1002");
        gestor.carregarCargaNavio("NAV-2", "CX-1000");
        gestor.carregarCargaNavio("NAV-2", "CX-1003");
    }

    private void tratarCadastrarNavio(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String nome = str(body, "nome");
        double capacidade = num(body, "capacidadeTransporte", 0);
        String corCasco = str(body, "corCascoHex");
        String berco = str(body, "berco");

        if (nome.isBlank() || capacidade <= 0) {
            enviarErro(ex, 400, "Informe um nome valido e capacidade maior que zero.");
            return;
        }
        if (!corCasco.isBlank() && !Navio.isCorCascoPermitida(corCasco)) {
            enviarErro(ex, 400, "Cor de casco fora da paleta naval oficial (somente tons navais escuros sao permitidos).");
            return;
        }

        boolean ok = gestor.cadastrarNavio(nome, capacidade, corCasco.isBlank() ? null : corCasco, berco.isBlank() ? null : berco);
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel cadastrar o navio.");
            return;
        }
        salvarPlanilha();
        enviarJson(ex, 201, "{\"ok\":true,\"mensagem\":\"Navio atracado e salvo em PatioPortuario.xlsx.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarPersonalizarNavio(HttpExchange ex, String idNavio) throws IOException {
        Navio navio = gestor.buscarNavio(idNavio);
        if (navio == null) {
            enviarErro(ex, 404, "Navio nao encontrado: " + idNavio);
            return;
        }
        Map<String, Object> body = lerJsonObjeto(ex);
        String nome = optStr(body, "nome");
        String corCasco = optStr(body, "corCascoHex");
        String corChamine = optStr(body, "corChamineHex");
        Boolean idVertical = optBool(body, "idVerticalPopa");
        String berco = optStr(body, "berco");

        if (corCasco != null && !corCasco.isBlank() && !Navio.isCorCascoPermitida(corCasco)) {
            enviarErro(ex, 400, "Cor de casco nao permitida. Escolha uma das 6 cores navais oficiais.");
            return;
        }

        boolean alterado = gestor.personalizarNavio(idNavio, nome, corCasco, corChamine, idVertical);
        if (berco != null && !berco.isBlank()) {
            alterado = navio.setBerco(berco) || alterado;
        }
        if (alterado) {
            AuditoriaPorto.registrarEventoSistema(
                    "PERSONALIZACAO",
                    navio.getIdNavio() + " (" + navio.getNome() + ") personalizado (" + navio.getCorCascoHex() + ")",
                    "navio"
            );
            salvarPlanilha();
        }
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Personalizacao do navio aplicada e salva em PatioPortuario.xlsx.\",\"estado\":"
                + jsonEstadoCompleto() + "}");
    }

    private void tratarDespacharNavio(HttpExchange ex, String idNavio) throws IOException {
        Navio navio = gestor.buscarNavio(idNavio);
        if (navio == null) {
            enviarErro(ex, 404, "Navio nao encontrado: " + idNavio);
            return;
        }
        if (navio.quantidadeCargasNavio() == 0) {
            enviarErro(ex, 400, "Despacho bloqueado: o navio " + idNavio + " nao possui cargas embarcadas.");
            return;
        }
        boolean ok = gestor.despacharNavio(idNavio);
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel despachar o navio " + idNavio + ".");
            return;
        }
        apiManager.sincronizarApenasCargasCadastradas(gestor);
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Navio " + esc(idNavio)
                + " despachado com sucesso! Auditoria e planilha atualizadas.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarRemoverNavioVazio(HttpExchange ex, String idNavio) throws IOException {
        boolean ok = gestor.removerNavioVazio(idNavio);
        if (!ok) {
            enviarErro(ex, 400, "Somente navios vazios podem ser removidos do berco.");
            return;
        }
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Navio vazio removido do berco.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarCadastrarCarga(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String descricao = str(body, "descricaoCarga");
        double peso = num(body, "pesoCarga", 0);
        boolean perigosa = bool(body, "perigosa", false);
        String corHex = str(body, "corHex");
        String etiqueta = str(body, "etiqueta");
        Double precoManual = optNum(body, "precoManualTonelada");
        if (precoManual != null && precoManual <= 0) {
            precoManual = null;
        }
        String tickerCustom = str(body, "tickerCustomizado");

        if (descricao.isBlank() || peso <= 0) {
            enviarErro(ex, 400, "Informe a descricao da carga e um peso maior que zero.");
            return;
        }

        boolean ok = gestor.cadastrarCarga(
                descricao,
                peso,
                perigosa,
                corHex.isBlank() ? null : corHex,
                etiqueta.isBlank() ? null : etiqueta,
                precoManual,
                tickerCustom
        );
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel cadastrar a carga.");
            return;
        }
        apiManager.sincronizarApenasCargasCadastradas(gestor);
        salvarPlanilha();
        enviarJson(ex, 201, "{\"ok\":true,\"mensagem\":\"Carga registrada no patio e salva em PatioPortuario.xlsx.\",\"estado\":"
                + jsonEstadoCompleto() + "}");
    }

    private void tratarPersonalizarCarga(HttpExchange ex, String idCarga) throws IOException {
        Carga carga = gestor.buscarCargaPatio(idCarga);
        if (carga == null) {
            enviarErro(ex, 404, "Carga nao encontrada no patio de espera: " + idCarga
                    + " (descarregue-a do navio para personalizar).");
            return;
        }
        Map<String, Object> body = lerJsonObjeto(ex);
        String corHex = optStr(body, "corHex");
        String etiqueta = optStr(body, "etiqueta");
        Double peso = optNum(body, "pesoCarga");
        Boolean perigosa = optBool(body, "perigosa");
        String descricao = optStr(body, "descricaoCarga");

        boolean alterado = gestor.personalizarCargaPatio(idCarga, corHex, etiqueta, peso, perigosa);
        if (descricao != null && !descricao.isBlank() && !descricao.equals(carga.getDescricaoCarga())) {
            alterado = carga.setDescricaoCarga(descricao) || alterado;
        }
        if (body.containsKey("precoManualTonelada")) {
            Double precoManual = optNum(body, "precoManualTonelada");
            Double anterior = carga.getPrecoManualTonelada();
            Double novoValor = (precoManual != null && precoManual > 0) ? precoManual : null;
            if ((anterior == null && novoValor != null)
                    || (anterior != null && !anterior.equals(novoValor))) {
                carga.setPrecoManualTonelada(novoValor);
                LoggerPorto.operacao(
                        CategoriaLog.PERSONALIZACAO,
                        "ServidorWebPorto",
                        "Preço manual da carga atualizado",
                        idCarga + " (" + carga.getDescricaoCarga() + ") · Preço manual: "
                                + (novoValor != null ? String.format(Locale.US, "R$ %.2f/t", novoValor) : "limpo (usar API)")
                );
                alterado = true;
            }
        }
        if (body.containsKey("tickerCustomizado")) {
            String ticker = str(body, "tickerCustomizado");
            if (!ticker.equals(carga.getTickerCustomizado())) {
                carga.setTickerCustomizado(ticker);
                LoggerPorto.operacao(
                        CategoriaLog.PERSONALIZACAO,
                        "ServidorWebPorto",
                        "Ticker customizado da carga atualizado",
                        idCarga + " · Ticker: " + (ticker.isBlank() ? "<vazio>" : ticker)
                );
                alterado = true;
            }
        }
        if (alterado) {
            apiManager.sincronizarApenasCargasCadastradas(gestor);
            salvarPlanilha();
        }
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Conteiner " + esc(idCarga)
                + " atualizado e salvo em PatioPortuario.xlsx.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarRemoverCarga(HttpExchange ex, String idCarga) throws IOException {
        boolean ok = gestor.removerCargaPatio(idCarga);
        if (!ok) {
            enviarErro(ex, 404, "Carga nao encontrada no patio: " + idCarga);
            return;
        }
        apiManager.sincronizarApenasCargasCadastradas(gestor);
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Carga " + esc(idCarga)
                + " removida do patio e planilha atualizada.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarEmbarcar(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String idNavio = str(body, "idNavio");
        String idCarga = str(body, "idCarga");

        Navio navio = gestor.buscarNavio(idNavio);
        Carga carga = gestor.buscarCargaPatio(idCarga);
        if (navio == null || carga == null) {
            enviarErro(ex, 404, "Navio ou carga no patio nao encontrados.");
            return;
        }

        boolean ok = gestor.carregarCargaNavio(idNavio, idCarga);
        salvarPlanilha();
        if (!ok) {
            double disp = AuditoriaPorto.capacidadeDisponivelNavio(navio);
            String msg = String.format(Locale.US,
                    "BLOQUEADO pela regra de seguranca 90%%: %s (%.2f t) excede o saldo disponivel de %s (%.2f t).",
                    idCarga, carga.getPesoCarga(), idNavio, disp);
            enviarJson(ex, 422, "{\"ok\":false,\"mensagem\":\"" + esc(msg) + "\",\"estado\":" + jsonEstadoCompleto() + "}");
            return;
        }

        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Carga " + esc(idCarga) + " embarcada no " + esc(idNavio)
                + " com sucesso!\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarEmbarcarLote(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String idNavio = str(body, "idNavio");
        List<String> idsCargas = strList(body, "idsCargas");

        if (idNavio.isBlank() || idsCargas.isEmpty()) {
            enviarErro(ex, 400, "Informe idNavio e uma lista nao vazia de idsCargas para o embarque em lote.");
            return;
        }

        Navio navio = gestor.buscarNavio(idNavio);
        if (navio == null) {
            enviarErro(ex, 404, "Navio nao encontrado: " + idNavio);
            return;
        }

        // Deduplica e calcula soma de peso para feedback claro em caso de ausencia ou bloqueio 90%
        java.util.Set<String> idsUnicos = new java.util.LinkedHashSet<>();
        List<String> ausentes = new ArrayList<>();
        double somaPeso = 0.0;
        for (String id : idsCargas) {
            if (id != null && !id.isBlank() && idsUnicos.add(id.trim())) {
                Carga c = gestor.buscarCargaPatio(id.trim());
                if (c == null) {
                    ausentes.add(id.trim());
                } else {
                    somaPeso += c.getPesoCarga();
                }
            }
        }
        if (idsUnicos.isEmpty()) {
            enviarErro(ex, 400, "Nenhum ID de carga valido informado para o embarque em lote.");
            return;
        }
        if (!ausentes.isEmpty()) {
            enviarErro(ex, 404, "Embarque em lote cancelado: carga(s) nao encontrada(s) no patio: " + String.join(", ", ausentes));
            return;
        }

        boolean ok = gestor.embarcarLoteCargas(idNavio, new ArrayList<>(idsUnicos));
        salvarPlanilha();
        if (!ok) {
            double disp = AuditoriaPorto.capacidadeDisponivelNavio(navio);
            String msg = String.format(Locale.US,
                    "BLOQUEADO pela regra de seguranca 90%%: lote de %d carga(s) (%.2f t) excede o saldo disponivel de %s (%.2f t). Nenhuma carga foi embarcada.",
                    idsUnicos.size(), somaPeso, idNavio, disp);
            enviarJson(ex, 422, "{\"ok\":false,\"mensagem\":\"" + esc(msg) + "\",\"estado\":" + jsonEstadoCompleto() + "}");
            return;
        }

        String msgOk = String.format(Locale.US,
                "Lote de %d carga(s) (%.2f t) embarcado atomicamente no %s e salvo em PatioPortuario.xlsx!",
                idsUnicos.size(), somaPeso, idNavio);
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"" + esc(msgOk) + "\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    // ==================== HANDLERS DE FUNCIONARIOS & TURNOS (Usuarios.xlsx) ====================

    private void tratarListarFuncionarios(HttpExchange ex) throws IOException {
        enviarJson(ex, 200, jsonFuncionariosPayload(null, null));
    }

    private void tratarCadastrarFuncionario(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String matricula = str(body, "matricula").toUpperCase(Locale.ROOT);
        String nome = str(body, "nome");
        String email = str(body, "email");
        String senha = str(body, "senha");
        String patioTurno = str(body, "patioTurno");
        if (patioTurno.isBlank()) {
            patioTurno = str(body, "turno");
        }
        String perfil = str(body, "perfil");
        boolean ativo = bool(body, "ativo", true);

        if (matricula.isBlank() || nome.isBlank() || email.isBlank() || senha.isBlank()) {
            enviarErro(ex, 400, "Preencha matricula, nome, e-mail e senha para cadastrar o funcionario.");
            return;
        }
        if (patioTurno.isBlank()) {
            List<TurnoOperacional> turnos = auth.listarTurnos();
            patioTurno = !turnos.isEmpty()
                    ? turnos.get(0).getDescricaoCompleta()
                    : "Pátio Principal — Terminal de Exportação (Turno A · 06:00–14:00)";
        }
        if (perfil.isBlank()) {
            perfil = "OPERADOR";
        }

        Operador novo = new Operador(matricula, email, nome, senha, patioTurno, perfil, ativo);
        boolean criado = auth.cadastrarOperador(novo);
        if (!criado) {
            enviarErro(ex, 409, "Ja existe um funcionario cadastrado com esta matricula ou e-mail em Usuarios.xlsx.");
            return;
        }

        AuditoriaPorto.registrarEventoSistema(
                "USUARIOS",
                "Funcionario cadastrado: " + novo.getNome() + " (" + novo.getMatricula() + " · " + novo.getPerfil() + ")",
                "criado"
        );
        enviarJson(ex, 201, jsonFuncionariosPayload(
                "Funcionario " + novo.getMatricula() + " cadastrado em Usuarios.xlsx.", novo));
    }

    private void tratarAtualizarFuncionario(HttpExchange ex, String matricula) throws IOException {
        if (matricula == null || matricula.isBlank()) {
            enviarErro(ex, 400, "Matricula nao informada.");
            return;
        }
        Operador existente = auth.getRepositorioUsuarios().buscarPorLogin(matricula);
        if (existente == null) {
            enviarErro(ex, 404, "Funcionario nao encontrado em Usuarios.xlsx: " + matricula);
            return;
        }

        Map<String, Object> body = lerJsonObjeto(ex);
        String nome = optStr(body, "nome");
        String email = optStr(body, "email");
        String senha = optStr(body, "senha");
        String patioTurno = optStr(body, "patioTurno");
        if (patioTurno == null) {
            patioTurno = optStr(body, "turno");
        }
        String perfil = optStr(body, "perfil");
        Boolean ativo = optBool(body, "ativo");

        Operador logado = auth.getOperadorLogado();
        if (Boolean.FALSE.equals(ativo) && logado != null
                && logado.getMatricula().equalsIgnoreCase(existente.getMatricula())) {
            enviarErro(ex, 400, "Nao e permitido desativar a propria conta enquanto estiver logado.");
            return;
        }

        boolean ok = auth.atualizarOperador(existente.getMatricula(), nome, email, senha, patioTurno, perfil, ativo);
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel atualizar o funcionario (verifique e-mail duplicado ou protecao do ultimo administrador ativo).");
            return;
        }

        Operador atualizado = auth.getRepositorioUsuarios().buscarPorLogin(existente.getMatricula());
        AuditoriaPorto.registrarEventoSistema(
                "USUARIOS",
                "Funcionario atualizado: " + existente.getMatricula(),
                "atualizado"
        );
        enviarJson(ex, 200, jsonFuncionariosPayload(
                "Funcionario " + existente.getMatricula() + " atualizado em Usuarios.xlsx.", atualizado));
    }

    private void tratarRemoverFuncionario(HttpExchange ex, String matricula) throws IOException {
        if (matricula == null || matricula.isBlank()) {
            enviarErro(ex, 400, "Matricula nao informada.");
            return;
        }
        Operador logado = auth.getOperadorLogado();
        if (logado != null && logado.getMatricula().equalsIgnoreCase(matricula.trim())) {
            LoggerPorto.seguranca(CategoriaLog.USUARIOS, "ServidorWebPorto",
                    "Auto-remoção via REST bloqueada", "Matrícula: " + matricula, false);
            enviarErro(ex, 400, "Auto-remocao bloqueada: voce nao pode remover a propria conta em sessao ativa.");
            return;
        }
        Operador existente = auth.getRepositorioUsuarios().buscarPorLogin(matricula.trim());
        if (existente == null) {
            enviarErro(ex, 404, "Funcionario nao encontrado em Usuarios.xlsx: " + matricula);
            return;
        }
        boolean removido = auth.removerOperador(existente.getMatricula());
        if (!removido) {
            enviarErro(ex, 400, "Remocao bloqueada: nao e permitido remover o ultimo administrador ativo ou o ultimo usuario do sistema.");
            return;
        }
        AuditoriaPorto.registrarEventoSistema(
                "USUARIOS",
                "Funcionario removido: " + existente.getMatricula() + " (" + existente.getNome() + ")",
                "removido"
        );
        enviarJson(ex, 200, jsonFuncionariosPayload(
                "Funcionario " + existente.getMatricula() + " removido de Usuarios.xlsx.", null));
    }

    private void tratarListarTurnos(HttpExchange ex) throws IOException {
        List<TurnoOperacional> turnos = auth.listarTurnos();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"ok\":true,\"arquivo\":\"")
                .append(esc(auth.getRepositorioUsuarios().getCaminhoArquivo().getFileName().toString()))
                .append("\",\"total\":").append(turnos.size())
                .append(",\"turnos\":").append(jsonListaTurnos(turnos)).append("}");
        enviarJson(ex, 200, sb.toString());
    }

    private void tratarCadastrarTurno(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String idTurno = str(body, "idTurno");
        String nome = str(body, "nome");
        String patioTerminal = str(body, "patioTerminal");
        if (patioTerminal.isBlank()) {
            patioTerminal = str(body, "patio");
        }
        String horarioInicio = str(body, "horarioInicio");
        String horarioFim = str(body, "horarioFim");
        boolean ativo = bool(body, "ativo", true);

        if (nome.isBlank() || patioTerminal.isBlank() || horarioInicio.isBlank() || horarioFim.isBlank()) {
            enviarErro(ex, 400, "Preencha nome, patioTerminal, horarioInicio e horarioFim para cadastrar o turno.");
            return;
        }

        TurnoOperacional novo = idTurno.isBlank()
                ? new TurnoOperacional(nome, patioTerminal, horarioInicio, horarioFim)
                : TurnoOperacional.reconstruir(idTurno, nome, patioTerminal, horarioInicio, horarioFim, ativo);
        novo.setAtivo(ativo);

        boolean criado = auth.cadastrarTurno(novo);
        if (!criado) {
            enviarErro(ex, 409, "Ja existe um turno operacional igual ou com mesmo ID em Usuarios.xlsx.");
            return;
        }
        AuditoriaPorto.registrarEventoSistema(
                "TURNOS",
                "Turno cadastrado: " + novo.getIdTurno() + " (" + novo.getDescricaoCompleta() + ")",
                "criado"
        );
        List<TurnoOperacional> turnos = auth.listarTurnos();
        enviarJson(ex, 201, "{\"ok\":true,\"mensagem\":\"Turno " + esc(novo.getIdTurno())
                + " cadastrado na aba Turnos de Usuarios.xlsx.\",\"turno\":" + jsonTurno(novo)
                + ",\"turnos\":" + jsonListaTurnos(turnos) + "}");
    }

    private void tratarRemoverTurno(HttpExchange ex, String idTurno) throws IOException {
        if (idTurno == null || idTurno.isBlank()) {
            enviarErro(ex, 400, "ID do turno nao informado.");
            return;
        }
        TurnoOperacional existente = auth.getRepositorioUsuarios().buscarTurnoPorId(idTurno.trim());
        if (existente == null) {
            enviarErro(ex, 404, "Turno operacional nao encontrado em Usuarios.xlsx: " + idTurno);
            return;
        }
        boolean removido = auth.removerTurno(existente.getIdTurno());
        if (!removido) {
            enviarErro(ex, 400, "Remocao bloqueada: nao e permitido remover o ultimo turno ativo do sistema.");
            return;
        }
        AuditoriaPorto.registrarEventoSistema(
                "TURNOS",
                "Turno removido: " + existente.getIdTurno() + " (" + existente.getNome() + ")",
                "removido"
        );
        List<TurnoOperacional> turnos = auth.listarTurnos();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Turno " + esc(existente.getIdTurno())
                + " removido de Usuarios.xlsx.\",\"turnos\":" + jsonListaTurnos(turnos) + "}");
    }

    private void tratarDescarregar(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String idNavio = str(body, "idNavio");
        String idCarga = str(body, "idCarga");

        boolean ok = gestor.descarregarCargaNavio(idNavio, idCarga);
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel descarregar " + idCarga + " de " + idNavio + ".");
            return;
        }
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Carga " + esc(idCarga)
                + " descarregada e devolvida ao patio com estorno auditado.\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarTransbordo(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String origem = str(body, "idNavioOrigem");
        String destino = str(body, "idNavioDestino");
        String idCarga = str(body, "idCarga");

        if (origem.equals(destino)) {
            enviarErro(ex, 400, "Selecione navios diferentes para origem e destino do transbordo.");
            return;
        }
        boolean ok = gestor.transferirCargaNavio(origem, destino, idCarga);
        salvarPlanilha();
        if (!ok) {
            enviarJson(ex, 422, "{\"ok\":false,\"mensagem\":\"Transbordo recusado: excede o limite de seguranca 90% no navio destino "
                    + esc(destino) + ".\",\"estado\":" + jsonEstadoCompleto() + "}");
            return;
        }
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Transbordo de " + esc(idCarga) + " (" + esc(origem) + " -> "
                + esc(destino) + ") concluido pelo guindaste!\",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarCadastrarApi(HttpExchange ex) throws IOException {
        Map<String, Object> body = lerJsonObjeto(ex);
        String nome = str(body, "nome");
        String url = str(body, "urlEndpoint");
        String token = str(body, "tokenBearer");
        String unidadeStr = str(body, "unidadePreco");
        String campoJson = str(body, "campoJsonValor");
        int intervalo = (int) num(body, "intervaloMinutos", 15);

        if (nome.isBlank() || url.isBlank()) {
            enviarErro(ex, 400, "Informe o nome da integracao e a URL do endpoint.");
            return;
        }

        UnidadePreco unidade = "REAIS_POR_QUILO".equalsIgnoreCase(unidadeStr) || "R$/kg".equalsIgnoreCase(unidadeStr)
                ? UnidadePreco.REAIS_POR_QUILO
                : UnidadePreco.REAIS_POR_TONELADA;

        ProvedorApi nova = apiManager.cadastrarApi(nome, url, token, unidade, campoJson, Math.max(1, intervalo));
        if (nova == null) {
            enviarErro(ex, 400, "Nao foi possivel cadastrar a API.");
            return;
        }
        AuditoriaPorto.registrarEventoSistema("API", "Nova fonte cadastrada: " + nova.getNome() + " (" + nova.getIdApi() + ")", "standby");
        salvarPlanilha();
        enviarJson(ex, 201, "{\"ok\":true,\"mensagem\":\"API " + esc(nova.getNome())
                + " cadastrada e salva em PatioPortuario.xlsx.\",\"api\":" + jsonProvedorApi(nova)
                + ",\"apis\":" + jsonListaApis() + "}");
    }

    private void tratarAtivarApi(HttpExchange ex, String idApi) throws IOException {
        boolean ok = apiManager.ativarApi(idApi);
        if (!ok) {
            enviarErro(ex, 404, "Provedor de API nao encontrado: " + idApi);
            return;
        }
        apiManager.sincronizarApenasCargasCadastradas(gestor);
        ProvedorApi ativa = apiManager.getApiAtiva();
        AuditoriaPorto.registrarEventoSistema("API", "Fonte de cotacoes ativada: " + (ativa != null ? ativa.getNome() : idApi), "ativa");
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"API " + esc(idApi) + " ativada e cotacoes sincronizadas!\",\"apis\":"
                + jsonListaApis() + ",\"estado\":" + jsonEstadoCompleto() + "}");
    }

    private void tratarTestarApi(HttpExchange ex, String idApi) throws IOException {
        ProvedorApi alvo = null;
        for (ProvedorApi p : apiManager.listarProvedores()) {
            if (p.getIdApi().equalsIgnoreCase(idApi)) {
                alvo = p;
                break;
            }
        }
        if (alvo == null) {
            enviarErro(ex, 404, "Provedor de API nao encontrado: " + idApi);
            return;
        }
        boolean conectouOnline = apiManager.testarConexaoApi(alvo.getIdApi());
        if (alvo.isAtiva()) {
            // Se o teste da API ativa passou, atualiza sob demanda; se falhou, mantem fallback/cache seguro
            apiManager.sincronizarApenasCargasCadastradas(gestor, true, conectouOnline);
        }
        salvarPlanilha();
        String msg = conectouOnline
                ? "Endpoint respondeu HTTP 2xx em " + alvo.getUltimaLatenciaMs() + " ms."
                : "Endpoint externo indisponivel no momento (" + alvo.getUltimaLatenciaMs()
                  + " ms). Fallback local de referencia contratual permanece ativo para operacao segura.";
        enviarJson(ex, 200, "{\"ok\":true,\"online\":" + conectouOnline + ",\"mensagem\":\"" + esc(msg)
                + "\",\"api\":" + jsonProvedorApi(alvo) + ",\"apis\":" + jsonListaApis() + "}");
    }

    private void tratarRemoverApi(HttpExchange ex, String idApi) throws IOException {
        boolean ok = apiManager.removerApi(idApi);
        if (!ok) {
            enviarErro(ex, 400, "Nao foi possivel remover a API (e necessario manter ao menos 1 provedor ativo).");
            return;
        }
        apiManager.sincronizarApenasCargasCadastradas(gestor);
        salvarPlanilha();
        enviarJson(ex, 200, "{\"ok\":true,\"mensagem\":\"Provedor " + esc(idApi) + " removido.\",\"apis\":" + jsonListaApis() + "}");
    }

    private void salvarPlanilha() {
        RepositorioPatioXlsx repo = auth.getRepositorioPatio();
        if (repo.isDesbloqueada()) {
            repo.salvarEstadoCompleto(gestor, apiManager);
        }
    }

    // ==================== ARQUIVOS ESTATICOS (PatioPortuario/web/) ====================

    private void handleStatic(HttpExchange ex) throws IOException {
        String metodo = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!"GET".equals(metodo) && !"HEAD".equals(metodo)) {
            ex.sendResponseHeaders(405, -1);
            ex.close();
            return;
        }

        String rawPath = ex.getRequestURI().getPath();
        if (rawPath == null || rawPath.isBlank() || "/".equals(rawPath)) {
            rawPath = "/index.html";
        }
        String relPath = decodificarUrl(rawPath).replaceFirst("^/+", "");
        Path arquivo = webRoot.resolve(relPath).normalize();

        if (!arquivo.startsWith(webRoot.normalize()) || !Files.exists(arquivo) || Files.isDirectory(arquivo)) {
            // Fallback SPA para index.html quando nao for asset com extensao
            if (!relPath.contains(".")) {
                arquivo = webRoot.resolve("index.html");
            } else {
                byte[] notFound = "Arquivo nao encontrado".getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                ex.sendResponseHeaders(404, notFound.length);
                if (!"HEAD".equals(metodo)) {
                    try (OutputStream os = ex.getResponseBody()) {
                        os.write(notFound);
                    }
                }
                ex.close();
                return;
            }
        }

        byte[] bytes = Files.readAllBytes(arquivo);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", mimeType(arquivo.getFileName().toString()));
        h.set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, "HEAD".equals(metodo) ? -1 : bytes.length);
        if (!"HEAD".equals(metodo)) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        }
        ex.close();
    }

    private static String mimeType(String nomeArquivo) {
        String lower = nomeArquivo.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml; charset=utf-8";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    // ==================== SERIALIZACAO JSON PURA (Locale.US) ====================

    private String jsonSessao() {
        RepositorioPatioXlsx repoPatio = auth.getRepositorioPatio();
        RepositorioUsuariosXlsx repoUsuarios = auth.getRepositorioUsuarios();
        Map<String, Integer> resumoExcel = repoPatio.isDesbloqueada()
                ? repoPatio.obterResumoBaseExcel(repoUsuarios)
                : null;
        return jsonSessao(resumoExcel);
    }

    private String jsonSessao(Map<String, Integer> resumoExcel) {
        RepositorioPatioXlsx repoPatio = auth.getRepositorioPatio();
        RepositorioUsuariosXlsx repoUsuarios = auth.getRepositorioUsuarios();
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"autenticado\":").append(auth.isAutenticado()).append(",");
        sb.append("\"operador\":").append(auth.getOperadorLogado() != null ? jsonOperador(auth.getOperadorLogado()) : "null").append(",");
        sb.append("\"planilhaTravadaNoDisco\":").append(repoPatio.estaTravadaNoDisco()).append(",");
        sb.append("\"planilhaDesbloqueada\":").append(repoPatio.isDesbloqueada()).append(",");
        sb.append("\"usuariosProtegidaNoDisco\":").append(repoUsuarios.estaProtegidaNoDisco()).append(",");
        sb.append("\"caminhoPlanilhaPatio\":\"").append(esc(repoPatio.getCaminhoArquivo().getFileName().toString())).append("\",");
        sb.append("\"caminhoPlanilhaUsuarios\":\"").append(esc(repoUsuarios.getCaminhoArquivo().getFileName().toString())).append("\",");
        sb.append("\"totalOperadores\":").append(auth.listarOperadores().size()).append(",");
        sb.append("\"resumoBaseExcel\":").append(jsonResumoBaseExcel(resumoExcel));
        sb.append("}");
        return sb.toString();
    }

    private String jsonResumoBaseExcel(Map<String, Integer> resumoExcel) {
        if (resumoExcel == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        int idx = 0;
        for (Map.Entry<String, Integer> entry : resumoExcel.entrySet()) {
            if (idx++ > 0) sb.append(",");
            sb.append("\"").append(esc(entry.getKey())).append("\":").append(entry.getValue() != null ? entry.getValue() : 0);
        }
        sb.append("}");
        return sb.toString();
    }

    private String jsonOperador(Operador op) {
        return "{"
                + "\"matricula\":\"" + esc(op.getMatricula()) + "\","
                + "\"email\":\"" + esc(op.getEmail()) + "\","
                + "\"nome\":\"" + esc(op.getNome()) + "\","
                + "\"patioTurno\":\"" + esc(op.getPatioTurno()) + "\","
                + "\"perfil\":\"" + esc(op.getPerfil()) + "\","
                + "\"ativo\":" + op.isAtivo()
                + "}";
    }

    private String jsonEstadoCompleto() {
        List<Navio> navios = gestor.listarNaviosOrdenados();
        List<Carga> cargasPatio = gestor.listarCargasPatio();
        cargasPatio.sort(Comparator.comparing(Carga::getIdCarga));
        List<CotacaoMaterial> cotacoes = apiManager.listarCotacoesCadastradas(gestor);
        List<NavioDespachado> naviosDespachados = gestor.getHistoricoNaviosDespachados();
        List<RegistroOperacao> historicoOperacoes = gestor.getHistoricoOperacoes();

        RepositorioPatioXlsx repoPatio = auth.getRepositorioPatio();
        RepositorioUsuariosXlsx repoUsuarios = auth.getRepositorioUsuarios();
        Map<String, Integer> resumoExcel = repoPatio.isDesbloqueada()
                ? repoPatio.obterResumoBaseExcel(repoUsuarios)
                : null;

        double valorEmbarcado = apiManager.calcularValorEmbarcadoTotal(gestor);
        double valorPatio = apiManager.calcularValorPatio(gestor);
        double valorTotal = valorEmbarcado + valorPatio;
        double tonEmbarcadas = gestor.pesoTotalEmbarcadoAtivo();
        double tonPatio = gestor.pesoTotalPatio();

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"sessao\":").append(jsonSessao(resumoExcel)).append(",");
        sb.append("\"resumoBaseExcel\":").append(jsonResumoBaseExcel(resumoExcel)).append(",");
        sb.append("\"statusApiCurto\":\"").append(esc(apiManager.getStatusCurtoTopbar())).append("\",");
        sb.append("\"statusApiCompleto\":\"").append(esc(apiManager.getStatusCompletoDashboard())).append("\",");
        sb.append("\"apiAtiva\":").append(apiManager.getApiAtiva() != null ? jsonProvedorApi(apiManager.getApiAtiva()) : "null").append(",");

        sb.append("\"resumoTerminal\":{");
        sb.append("\"valorTotalTerminalBrl\":").append(fmtNum(valorTotal)).append(",");
        sb.append("\"valorEmbarcadoBrl\":").append(fmtNum(valorEmbarcado)).append(",");
        sb.append("\"valorNoCaisBrl\":").append(fmtNum(valorPatio)).append(",");
        sb.append("\"toneladasEmbarcadas\":").append(fmtNum(tonEmbarcadas)).append(",");
        sb.append("\"toneladasPatio\":").append(fmtNum(tonPatio)).append(",");
        sb.append("\"toneladasTotais\":").append(fmtNum(tonEmbarcadas + tonPatio)).append(",");
        sb.append("\"capacidadeLivreFrota\":").append(fmtNum(gestor.capacidadeLivreTotalFrota())).append(",");
        sb.append("\"margemSegura\":").append(fmtNum(AuditoriaPorto.getMargemSegura())).append(",");
        sb.append("\"totalNavios\":").append(navios.size()).append(",");
        sb.append("\"totalCargasPatio\":").append(cargasPatio.size()).append(",");
        sb.append("\"totalCargasTerminal\":").append(gestor.listarTodasCargasDoTerminal().size());
        sb.append("},");

        // Navios ordenados
        sb.append("\"navios\":[");
        for (int i = 0; i < navios.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonNavio(navios.get(i)));
        }
        sb.append("],");

        // Cargas no patio
        sb.append("\"cargasPatio\":[");
        for (int i = 0; i < cargasPatio.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonCarga(cargasPatio.get(i), "PATIO"));
        }
        sb.append("],");

        // Auditoria
        sb.append("\"auditoria\":{");
        sb.append("\"transportadoPortoTotal\":").append(fmtNum(AuditoriaPorto.getTransportadoPortoTotal())).append(",");
        sb.append("\"naviosDespachadosTotal\":").append(AuditoriaPorto.getNaviosDespachadosTotal()).append(",");
        sb.append("\"estornosDescargaTotal\":").append(fmtNum(AuditoriaPorto.getEstornosDescargaTotal())).append(",");
        sb.append("\"bloqueiosMargemTotal\":").append(AuditoriaPorto.getBloqueiosMargemTotal()).append(",");
        sb.append("\"extrato\":[");
        List<RegistroAuditoria> extrato = AuditoriaPorto.getExtratoAuditoria();
        for (int i = 0; i < extrato.size(); i++) {
            if (i > 0) sb.append(",");
            RegistroAuditoria r = extrato.get(i);
            sb.append("{")
                    .append("\"hora\":\"").append(esc(r.getHoraFormatada())).append("\",")
                    .append("\"dataHora\":\"").append(esc(r.getDataHoraFormatada())).append("\",")
                    .append("\"evento\":\"").append(esc(r.getEvento())).append("\",")
                    .append("\"operacao\":\"").append(esc(r.getOperacao())).append("\",")
                    .append("\"deltaToneladas\":").append(fmtNum(r.getDeltaToneladas())).append(",")
                    .append("\"deltaTexto\":\"").append(esc(r.getDeltaTexto())).append("\"")
                    .append("}");
        }
        sb.append("]},");

        // APIs e Cotacoes
        sb.append("\"apis\":[");
        List<ProvedorApi> provedores = apiManager.listarProvedores();
        for (int i = 0; i < provedores.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonProvedorApi(provedores.get(i)));
        }
        sb.append("],");

        sb.append("\"cotacoes\":[");
        for (int i = 0; i < cotacoes.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonCotacao(cotacoes.get(i)));
        }
        sb.append("],");

        // Historico de navios despachados e operacoes (abas Excel 2 e 4)
        sb.append("\"naviosDespachados\":[");
        for (int i = 0; i < naviosDespachados.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonNavioDespachado(naviosDespachados.get(i)));
        }
        sb.append("],");

        sb.append("\"historicoOperacoes\":[");
        for (int i = 0; i < historicoOperacoes.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonOperacao(historicoOperacoes.get(i)));
        }
        sb.append("]");

        sb.append("}");
        return sb.toString();
    }

    private String jsonNavioDespachado(NavioDespachado nd) {
        return "{"
                + "\"idNavio\":\"" + esc(nd.getIdNavio()) + "\","
                + "\"nome\":\"" + esc(nd.getNome()) + "\","
                + "\"berco\":\"" + esc(nd.getBerco()) + "\","
                + "\"capacidadeTransporte\":" + fmtNum(nd.getCapacidadeTransporte()) + ","
                + "\"pesoDespachado\":" + fmtNum(nd.getPesoDespachado()) + ","
                + "\"quantidadeCargas\":" + nd.getQuantidadeCargas() + ","
                + "\"cargasResumo\":\"" + esc(nd.getCargasResumo()) + "\","
                + "\"operador\":\"" + esc(nd.getOperador()) + "\","
                + "\"dataHoraDespacho\":\"" + esc(nd.getDataHoraDespacho().format(ISO_FMT)) + "\","
                + "\"dataHoraFormatada\":\"" + esc(nd.getDataHoraFormatada()) + "\""
                + "}";
    }

    private String jsonOperacao(RegistroOperacao op) {
        return "{"
                + "\"idOperacao\":\"" + esc(op.getIdOperacao()) + "\","
                + "\"dataHora\":\"" + esc(op.getDataHora().format(ISO_FMT)) + "\","
                + "\"dataHoraFormatada\":\"" + esc(op.getDataHoraFormatada()) + "\","
                + "\"tipoOperacao\":\"" + esc(op.getTipoOperacao()) + "\","
                + "\"idCarga\":\"" + esc(op.getIdCarga()) + "\","
                + "\"origem\":\"" + esc(op.getOrigem()) + "\","
                + "\"destino\":\"" + esc(op.getDestino()) + "\","
                + "\"pesoToneladas\":" + fmtNum(op.getPesoToneladas()) + ","
                + "\"operador\":\"" + esc(op.getOperador()) + "\","
                + "\"resumo\":\"" + esc(op.getResumo()) + "\""
                + "}";
    }

    private String jsonNavio(Navio n) {
        double pesoAtual = n.pesoAtualNavio();
        double limiteSeguro = AuditoriaPorto.limiteSeguroNavio(n);
        double disponivel = AuditoriaPorto.capacidadeDisponivelNavio(n);
        double pct = n.percentualOcupacaoMargem(AuditoriaPorto.getMargemSegura());
        double valorBrl = apiManager.calcularValorNavio(n);

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"idNavio\":\"").append(esc(n.getIdNavio())).append("\",");
        sb.append("\"numeroSequencial\":").append(n.getNumeroSequencial()).append(",");
        sb.append("\"nome\":\"").append(esc(n.getNome())).append("\",");
        sb.append("\"capacidadeTransporte\":").append(fmtNum(n.getCapacidadeTransporte())).append(",");
        sb.append("\"limiteSeguro\":").append(fmtNum(limiteSeguro)).append(",");
        sb.append("\"pesoAtual\":").append(fmtNum(pesoAtual)).append(",");
        sb.append("\"capacidadeDisponivel\":").append(fmtNum(disponivel)).append(",");
        sb.append("\"percentualOcupacao\":").append(fmtNum(pct)).append(",");
        sb.append("\"corCascoHex\":\"").append(esc(n.getCorCascoHex())).append("\",");
        sb.append("\"corChamineHex\":\"").append(esc(n.getCorChamineHex())).append("\",");
        sb.append("\"berco\":\"").append(esc(n.getBerco())).append("\",");
        sb.append("\"idVerticalPopa\":").append(n.isIdVerticalPopa()).append(",");
        sb.append("\"possuiCargaPerigosa\":").append(n.possuiCargaPerigosa()).append(",");
        sb.append("\"quantidadeCargas\":").append(n.quantidadeCargasNavio()).append(",");
        sb.append("\"valorTotalBrl\":").append(fmtNum(valorBrl)).append(",");
        sb.append("\"cargas\":[");
        List<Carga> cargas = n.getCargasNavio();
        for (int i = 0; i < cargas.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonCarga(cargas.get(i), n.getIdNavio()));
        }
        sb.append("]}");
        return sb.toString();
    }

    private String jsonCarga(Carga c, String localizacao) {
        CotacaoMaterial cot = apiManager.obterCotacao(c.getCodigoCommodity());
        boolean temManual = c.getPrecoManualTonelada() != null && c.getPrecoManualTonelada() > 0;
        boolean semCotacaoAutomatica = !temManual && (cot == null || cot.isSemCotacaoAutomatica());
        double precoTon = temManual
                ? c.getPrecoManualTonelada()
                : (semCotacaoAutomatica ? 0.0 : cot.getPrecoPorToneladaBrl());
        double valorBrl = apiManager.calcularValorCarga(c);
        String fonteCotacao = temManual
                ? "Preço Manual (Operador)"
                : (cot != null ? cot.getFonteApi() : GerenciadorApisCotacao.FONTE_SEM_COTACAO);
        String precoManualJson = temManual ? fmtNum(c.getPrecoManualTonelada()) : "null";
        return "{"
                + "\"idCarga\":\"" + esc(c.getIdCarga()) + "\","
                + "\"descricaoCarga\":\"" + esc(c.getDescricaoCarga()) + "\","
                + "\"pesoCarga\":" + fmtNum(c.getPesoCarga()) + ","
                + "\"perigosa\":" + c.isPerigosa() + ","
                + "\"corHex\":\"" + esc(c.getCorHex()) + "\","
                + "\"etiqueta\":\"" + esc(c.getEtiqueta()) + "\","
                + "\"codigoCommodity\":\"" + esc(c.getCodigoCommodity()) + "\","
                + "\"localizacao\":\"" + esc(localizacao) + "\","
                + "\"precoPorTonelada\":" + fmtNum(precoTon) + ","
                + "\"precoPorQuilo\":" + fmtNum(precoTon / 1000.0) + ","
                + "\"valorTotalBrl\":" + fmtNum(valorBrl) + ","
                + "\"precoManualTonelada\":" + precoManualJson + ","
                + "\"tickerCustomizado\":\"" + esc(c.getTickerCustomizado()) + "\","
                + "\"semCotacaoAutomatica\":" + semCotacaoAutomatica + ","
                + "\"fonteCotacao\":\"" + esc(fonteCotacao) + "\""
                + "}";
    }

    private String jsonProvedorApi(ProvedorApi p) {
        return "{"
                + "\"idApi\":\"" + esc(p.getIdApi()) + "\","
                + "\"nome\":\"" + esc(p.getNome()) + "\","
                + "\"urlEndpoint\":\"" + esc(p.getUrlEndpoint()) + "\","
                + "\"tokenMascarado\":\"" + esc(mascararToken(p.getTokenBearer())) + "\","
                + "\"unidadePreco\":\"" + esc(p.getUnidadePreco().name()) + "\","
                + "\"unidadeSimbolo\":\"" + esc(p.getUnidadePreco().getSimbolo()) + "\","
                + "\"campoJsonValor\":\"" + esc(p.getCampoJsonValor()) + "\","
                + "\"intervaloMinutos\":" + p.getIntervaloMinutos() + ","
                + "\"ativa\":" + p.isAtiva() + ","
                + "\"conectada\":" + p.isConectada() + ","
                + "\"ultimaSincronizacao\":\"" + esc(p.getUltimaSincronizacao() != null ? p.getUltimaSincronizacao().format(ISO_FMT) : "") + "\","
                + "\"ultimaLatenciaMs\":" + p.getUltimaLatenciaMs() + ","
                + "\"statusCurto\":\"" + esc(p.getStatusCurtoTopbar()) + "\","
                + "\"statusCompleto\":\"" + esc(p.getStatusCompletoDashboard()) + "\""
                + "}";
    }

    private String jsonCotacao(CotacaoMaterial c) {
        return "{"
                + "\"codigoCommodity\":\"" + esc(c.getCodigoCommodity()) + "\","
                + "\"nomeExibicao\":\"" + esc(c.getNomeExibicao()) + "\","
                + "\"precoPorToneladaBrl\":" + fmtNum(c.getPrecoPorToneladaBrl()) + ","
                + "\"precoPorQuiloBrl\":" + fmtNum(c.getPrecoPorQuiloBrl()) + ","
                + "\"fonteApi\":\"" + esc(c.getFonteApi()) + "\","
                + "\"fonteCotacao\":\"" + esc(c.getFonteApi()) + "\","
                + "\"atualizadoEm\":\"" + esc(c.getAtualizadoEm() != null ? c.getAtualizadoEm().format(ISO_FMT) : "") + "\","
                + "\"origemOnline\":" + c.isOrigemOnline() + ","
                + "\"semCotacaoAutomatica\":" + c.isSemCotacaoAutomatica() + ","
                + "\"tickerUtilizado\":\"" + esc(c.getTickerUtilizado()) + "\""
                + "}";
    }

    private String jsonTurno(TurnoOperacional t) {
        return "{"
                + "\"idTurno\":\"" + esc(t.getIdTurno()) + "\","
                + "\"nome\":\"" + esc(t.getNome()) + "\","
                + "\"patioTerminal\":\"" + esc(t.getPatioTerminal()) + "\","
                + "\"horarioInicio\":\"" + esc(t.getHorarioInicio()) + "\","
                + "\"horarioFim\":\"" + esc(t.getHorarioFim()) + "\","
                + "\"ativo\":" + t.isAtivo() + ","
                + "\"descricaoCompleta\":\"" + esc(t.getDescricaoCompleta()) + "\","
                + "\"labelCompleto\":\"" + esc(t.getDescricaoCompleta()) + "\""
                + "}";
    }

    private String jsonListaTurnos(List<TurnoOperacional> turnos) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < turnos.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonTurno(turnos.get(i)));
        }
        sb.append("]");
        return sb.toString();
    }

    private String jsonFuncionariosPayload(String mensagem, Operador funcionarioDestaque) {
        List<Operador> operadores = auth.listarOperadores();
        List<TurnoOperacional> turnos = auth.listarTurnos();
        int ativos = 0;
        int admins = 0;
        for (Operador op : operadores) {
            if (op.isAtivo()) {
                ativos++;
            }
            if ("ADMINISTRADOR".equalsIgnoreCase(op.getPerfil())) {
                admins++;
            }
        }
        Operador logado = auth.getOperadorLogado();
        String matriculaLogada = logado != null ? logado.getMatricula() : "";
        String nomeArquivo = auth.getRepositorioUsuarios().getCaminhoArquivo().getFileName().toString();

        StringBuilder sb = new StringBuilder();
        sb.append("{\"ok\":true,");
        if (mensagem != null && !mensagem.isBlank()) {
            sb.append("\"mensagem\":\"").append(esc(mensagem)).append("\",");
        }
        if (funcionarioDestaque != null) {
            sb.append("\"funcionario\":").append(jsonOperador(funcionarioDestaque)).append(",");
        }
        sb.append("\"funcionarios\":[");
        for (int i = 0; i < operadores.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonOperador(operadores.get(i)));
        }
        sb.append("],\"turnos\":").append(jsonListaTurnos(turnos)).append(",");
        sb.append("\"resumo\":{")
                .append("\"total\":").append(operadores.size()).append(",")
                .append("\"ativos\":").append(ativos).append(",")
                .append("\"inativos\":").append(operadores.size() - ativos).append(",")
                .append("\"administradores\":").append(admins).append(",")
                .append("\"turnos\":").append(turnos.size()).append(",")
                .append("\"totalTurnos\":").append(turnos.size()).append(",")
                .append("\"arquivo\":\"").append(esc(nomeArquivo)).append("\"")
                .append("},");
        sb.append("\"matriculaLogada\":\"").append(esc(matriculaLogada)).append("\",");
        sb.append("\"sessao\":").append(jsonSessao());
        sb.append("}");
        return sb.toString();
    }

    private String jsonListaApis() {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"statusApiCurto\":\"").append(esc(apiManager.getStatusCurtoTopbar())).append("\",");
        sb.append("\"statusApiCompleto\":\"").append(esc(apiManager.getStatusCompletoDashboard())).append("\",");
        sb.append("\"provedores\":[");
        List<ProvedorApi> provedores = apiManager.listarProvedores();
        for (int i = 0; i < provedores.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonProvedorApi(provedores.get(i)));
        }
        sb.append("],\"cotacoes\":[");
        List<CotacaoMaterial> cotacoes = apiManager.listarCotacoesCadastradas(gestor);
        for (int i = 0; i < cotacoes.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonCotacao(cotacoes.get(i)));
        }
        sb.append("]}");
        return sb.toString();
    }

    private String jsonDashboard(ResumoDashboard d) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"escopoAtivo\":\"").append(esc(d.getEscopoAtivo())).append("\",");
        sb.append("\"statusApiFormatado\":\"").append(esc(d.getStatusApiFormatado())).append("\",");
        sb.append("\"valorTotalEscopoBrl\":").append(fmtNum(d.getValorTotalEscopoBrl())).append(",");
        sb.append("\"valorEmbarcadoNaviosBrl\":").append(fmtNum(d.getValorEmbarcadoNaviosBrl())).append(",");
        sb.append("\"valorNoCaisBrl\":").append(fmtNum(d.getValorNoCaisBrl())).append(",");
        sb.append("\"toneladasTotaisEscopo\":").append(fmtNum(d.getToneladasTotaisEscopo())).append(",");
        sb.append("\"toneladasEmbarcadas\":").append(fmtNum(d.getToneladasEmbarcadas())).append(",");
        sb.append("\"toneladasNoCais\":").append(fmtNum(d.getToneladasNoCais())).append(",");
        sb.append("\"ticketMedioPorTonelada\":").append(fmtNum(d.getTicketMedioPorTonelada())).append(",");
        sb.append("\"cardCaisFixo\":").append(jsonEscopoCard(d.getCardCaisFixo())).append(",");

        sb.append("\"cardsNaviosOrdenados\":[");
        List<ResumoEscopoCard> cards = d.getCardsNaviosOrdenados();
        for (int i = 0; i < cards.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonEscopoCard(cards.get(i)));
        }
        sb.append("],");

        sb.append("\"materiaisPorTipo\":[");
        List<ResumoMaterial> mats = d.getMateriaisPorTipo();
        for (int i = 0; i < mats.size(); i++) {
            if (i > 0) sb.append(",");
            ResumoMaterial m = mats.get(i);
            String precoManualMatJson = (m.getPrecoManualTonelada() != null && m.getPrecoManualTonelada() > 0)
                    ? fmtNum(m.getPrecoManualTonelada())
                    : "null";
            sb.append("{")
                    .append("\"codigoCommodity\":\"").append(esc(m.getCodigoCommodity())).append("\",")
                    .append("\"nomeMaterial\":\"").append(esc(m.getNomeMaterial())).append("\",")
                    .append("\"toneladas\":").append(fmtNum(m.getToneladas())).append(",")
                    .append("\"percentualVolume\":").append(fmtNum(m.getPercentualVolume())).append(",")
                    .append("\"precoPorTonelada\":").append(fmtNum(m.getPrecoPorTonelada())).append(",")
                    .append("\"precoPorQuilo\":").append(fmtNum(m.getPrecoPorQuilo())).append(",")
                    .append("\"valorTotalBrl\":").append(fmtNum(m.getValorTotalBrl())).append(",")
                    .append("\"semCotacaoAutomatica\":").append(m.isSemCotacaoAutomatica()).append(",")
                    .append("\"precoManualTonelada\":").append(precoManualMatJson).append(",")
                    .append("\"possuiPerigosa\":").append(m.isPossuiPerigosa()).append(",")
                    .append("\"corHex\":\"").append(esc(m.getCorHex())).append("\",")
                    .append("\"locaisFormatado\":\"").append(esc(m.getLocaisFormatado())).append("\"")
                    .append("}");
        }
        sb.append("],");

        sb.append("\"cotacoesApenasCadastrados\":[");
        List<CotacaoMaterial> cots = d.getCotacoesApenasCadastrados();
        for (int i = 0; i < cots.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(jsonCotacao(cots.get(i)));
        }
        sb.append("]}");
        return sb.toString();
    }

    private String jsonEscopoCard(ResumoEscopoCard c) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"idEscopo\":\"").append(esc(c.getIdEscopo())).append("\",");
        sb.append("\"titulo\":\"").append(esc(c.getTitulo())).append("\",");
        sb.append("\"subtitulo\":\"").append(esc(c.getSubtitulo())).append("\",");
        sb.append("\"fixoNoTopo\":").append(c.isFixoNoTopo()).append(",");
        sb.append("\"toneladasAtuais\":").append(fmtNum(c.getToneladasAtuais())).append(",");
        sb.append("\"limiteSeguro\":").append(fmtNum(c.getLimiteSeguro())).append(",");
        sb.append("\"percentualMargem\":").append(fmtNum(c.getPercentualMargem())).append(",");
        sb.append("\"valorTotalBrl\":").append(fmtNum(c.getValorTotalBrl())).append(",");
        sb.append("\"quantidadeCargas\":").append(c.getQuantidadeCargas()).append(",");
        sb.append("\"corTopoHex\":\"").append(esc(c.getCorTopoHex())).append("\",");
        sb.append("\"cargasResumo\":[");
        List<String> resumo = c.getCargasResumo();
        for (int i = 0; i < resumo.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(esc(resumo.get(i))).append("\"");
        }
        sb.append("]}");
        return sb.toString();
    }

    // ==================== UTILITARIOS HTTP & JSON PURO ====================

    private static void aplicarHeadersCors(HttpExchange ex) {
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private static void enviarJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
        ex.close();
    }

    private static void enviarErro(HttpExchange ex, int status, String mensagem) throws IOException {
        enviarJson(ex, status, "{\"ok\":false,\"erro\":\"" + esc(mensagem) + "\",\"mensagem\":\"" + esc(mensagem) + "\"}");
    }

    private static String extrairSegmento(String path, String prefixo, String sufixo) {
        String meio = path.substring(prefixo.length(), path.length() - sufixo.length());
        return decodificarUrl(meio);
    }

    private static String decodificarUrl(String texto) {
        return URLDecoder.decode(texto, StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String par : rawQuery.split("&")) {
            int idx = par.indexOf('=');
            if (idx > 0) {
                map.put(decodificarUrl(par.substring(0, idx)), decodificarUrl(par.substring(idx + 1)));
            } else if (!par.isBlank()) {
                map.put(decodificarUrl(par), "");
            }
        }
        return map;
    }

    private static String mascararToken(String token) {
        if (token == null || token.isBlank()) return "";
        if (token.length() <= 6) return "••••••";
        return token.substring(0, 4) + "••••" + token.substring(token.length() - 2);
    }

    private static String fmtNum(double valor) {
        if (Double.isNaN(valor) || Double.isInfinite(valor)) {
            return "0.00";
        }
        return String.format(Locale.US, "%.2f", valor);
    }

    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static Map<String, Object> lerJsonObjeto(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) {
                return new LinkedHashMap<>();
            }
            JsonParser parser = new JsonParser(raw);
            Object parsed = parser.parseValue();
            if (parsed instanceof Map<?, ?> m) {
                Map<String, Object> result = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : m.entrySet()) {
                    result.put(String.valueOf(entry.getKey()), entry.getValue());
                }
                return result;
            }
            throw new IllegalArgumentException("Corpo JSON invalido: esperado um objeto JSON.");
        }
    }

    private static String str(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String optStr(Map<String, Object> map, String key) {
        if (!map.containsKey(key) || map.get(key) == null) return null;
        return String.valueOf(map.get(key)).trim();
    }

    private static List<String> strList(Map<String, Object> map, String key) {
        List<String> result = new ArrayList<>();
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return result;
        }
        Object v = map.get(key);
        if (v instanceof List<?> lista) {
            for (Object item : lista) {
                if (item != null) {
                    String s = String.valueOf(item).trim();
                    if (!s.isEmpty()) {
                        result.add(s);
                    }
                }
            }
        }
        return result;
    }

    private static double num(Map<String, Object> map, String key, double padrao) {
        Double v = optNum(map, key);
        return v != null ? v : padrao;
    }

    private static Double optNum(Map<String, Object> map, String key) {
        if (!map.containsKey(key) || map.get(key) == null) return null;
        Object v = map.get(key);
        if (v instanceof Number n) return n.doubleValue();
        String s = String.valueOf(v).trim().replace(",", ".");
        if (s.isEmpty()) return null;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean bool(Map<String, Object> map, String key, boolean padrao) {
        Boolean v = optBool(map, key);
        return v != null ? v : padrao;
    }

    private static Boolean optBool(Map<String, Object> map, String key) {
        if (!map.containsKey(key) || map.get(key) == null) return null;
        Object v = map.get(key);
        if (v instanceof Boolean b) return b;
        String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
        if ("true".equals(s) || "1".equals(s) || "sim".equals(s)) return true;
        if ("false".equals(s) || "0".equals(s) || "nao".equals(s)) return false;
        return null;
    }

    /**
     * Parser JSON minimalista e seguro em Java puro (suporta objetos, arrays, strings c/ escapes, numeros, booleanos e null).
     */
    private static final class JsonParser {
        private final String src;
        private int pos = 0;

        JsonParser(String src) {
            this.src = src;
        }

        Object parseValue() {
            skipWhitespace();
            if (pos >= src.length()) return null;
            char ch = src.charAt(pos);
            return switch (ch) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't', 'f' -> parseBoolean();
                case 'n' -> parseNull();
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // '{'
            skipWhitespace();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (pos < src.length()) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                if (!peek(':')) {
                    throw new IllegalArgumentException("Esperado ':' apos chave JSON.");
                }
                pos++;
                Object val = parseValue();
                map.put(key, val);
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek('}')) {
                    pos++;
                    break;
                } else {
                    throw new IllegalArgumentException("JSON malformado na posicao " + pos);
                }
            }
            return map;
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++; // '['
            skipWhitespace();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (pos < src.length()) {
                list.add(parseValue());
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek(']')) {
                    pos++;
                    break;
                } else {
                    throw new IllegalArgumentException("Array JSON malformado na posicao " + pos);
                }
            }
            return list;
        }

        private String parseString() {
            if (!peek('"')) {
                throw new IllegalArgumentException("Esperado '\"' na posicao " + pos);
            }
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char ch = src.charAt(pos++);
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch == '\\' && pos < src.length()) {
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 <= src.length()) {
                                String hex = src.substring(pos, pos + 4);
                                sb.append((char) Integer.parseInt(hex, 16));
                                pos += 4;
                            }
                        }
                        default -> sb.append(esc);
                    }
                } else {
                    sb.append(ch);
                }
            }
            throw new IllegalArgumentException("String JSON nao finalizada.");
        }

        private Boolean parseBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Booleano JSON invalido na posicao " + pos);
        }

        private Object parseNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Literal JSON invalido na posicao " + pos);
        }

        private Number parseNumber() {
            int start = pos;
            while (pos < src.length()) {
                char ch = src.charAt(pos);
                if ((ch >= '0' && ch <= '9') || ch == '-' || ch == '+' || ch == '.' || ch == 'e' || ch == 'E') {
                    pos++;
                } else {
                    break;
                }
            }
            String token = src.substring(start, pos);
            if (token.isEmpty()) {
                throw new IllegalArgumentException("Numero JSON invalido na posicao " + pos);
            }
            return Double.parseDouble(token);
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }
    }
}
