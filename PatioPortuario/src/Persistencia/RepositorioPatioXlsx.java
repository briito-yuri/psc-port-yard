package Persistencia;

import Api.CatalogoCommoditiesGratuitas;
import Api.CotacaoMaterial;
import Api.GerenciadorApisCotacao;
import Api.ProvedorApi;
import Api.UnidadePreco;
import Gerenciadoras.AuditoriaPorto;
import Gerenciadoras.GestorPatio;
import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;
import Objects.NavioDespachado;
import Objects.RegistroAuditoria;
import Objects.RegistroOperacao;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Repositorio principal de dados operacionais em planilha .xlsx protegida por senha (PatioPortuario.xlsx).
 *
 * Contem TODAS as 9 abas funcionais do sistema:
 * 1. Navios
 * 2. Navios_Despachados
 * 3. Cargas
 * 4. Historico_Operacoes
 * 5. APIs
 * 6. Cotacoes_Cache
 * 7. Auditoria
 * 8. Metricas
 * 9. Configuracoes
 *
 * Ciclo de seguranca:
 * - Ao inicializar, verifica se PatioPortuario.xlsx existe; se nao existir, cria automaticamente
 *   com todas as 9 abas e ja trava com a senha do codigo (AES-256-GCM + PBKDF2 + somente leitura + OOXML).
 * - Enquanto o usuario esta DESLOGADO, a planilha fica TRAVADA (criptografada no disco e bloqueada para CRUD).
 * - Quando o usuario LOGA, desbloquearParaCrud() descriptografa o .xlsx (mantendo a protecao nativa Excel),
 *   migra automaticamente abas ausentes de versoes anteriores e libera todas as operacoes de CRUD.
 * - Quando o usuario DESLOGA, salvarETravar() ou travarPlanilha() grava todas as 9 abas e
 *   re-criptografa o .xlsx no disco, travando o CRUD novamente ate o proximo login.
 */
public class RepositorioPatioXlsx {

    public static final String ABA_NAVIOS = "Navios";
    public static final String ABA_NAVIOS_DESPACHADOS = "Navios_Despachados";
    public static final String ABA_CARGAS = "Cargas";
    public static final String ABA_HISTORICO_OPERACOES = "Historico_Operacoes";
    public static final String ABA_APIS = "APIs";
    public static final String ABA_COTACOES_CACHE = "Cotacoes_Cache";
    public static final String ABA_AUDITORIA = "Auditoria";
    public static final String ABA_METRICAS = "Metricas";
    public static final String ABA_CONFIGURACOES = "Configuracoes";

    public static final String CFG_ESCOPO_DASHBOARD_PADRAO = "escopo_dashboard_padrao";
    public static final String CFG_MARGEM_SEGURA = "margem_segura";
    public static final String CFG_CACHE_API_MINUTOS = "cache_api_minutos";
    public static final String CFG_ULTIMO_OPERADOR = "ultimo_operador";

    private static final List<String> CAB_NAVIOS = List.of(
            "ID_Navio", "Numero_Seq", "Nome", "Capacidade_t", "Cor_Casco", "Cor_Chamine", "Berco", "ID_Vertical_Popa"
    );
    private static final List<String> CAB_NAVIOS_DESPACHADOS = List.of(
            "ID_Navio", "Nome", "Berco", "Capacidade_t", "Peso_Despachado_t", "Qtd_Cargas",
            "Cargas_Resumo", "Operador", "Data_Hora_Despacho"
    );
    private static final List<String> CAB_CARGAS = List.of(
            "ID_Carga", "Descricao", "Peso_t", "Perigosa", "Cor_Hex", "Etiqueta", "Codigo_Commodity", "Localizacao",
            "Preco_Manual_t", "Ticker_Custom"
    );
    private static final List<String> CAB_HISTORICO_OPERACOES = List.of(
            "ID_Op", "Data_Hora", "Tipo_Operacao", "ID_Carga", "Origem", "Destino", "Peso_t", "Operador", "Resumo"
    );
    private static final List<String> CAB_APIS = List.of(
            "ID_API", "Nome", "URL_Endpoint", "Token_Bearer", "Unidade_Preco", "Campo_JSON",
            "Intervalo_Min", "Ativa", "Conectada", "Ultima_Sinc", "Latencia_ms"
    );
    private static final List<String> CAB_COTACOES_CACHE = List.of(
            "Codigo_Commodity", "Nome_Exibicao", "Preco_Tonelada_BRL", "Preco_Quilo_BRL", "Fonte_API", "Data_Hora_Consulta"
    );
    private static final List<String> CAB_AUDITORIA = List.of(
            "Data_Hora_ISO", "Evento", "Operacao", "Delta_Toneladas", "Delta_Texto"
    );
    private static final List<String> CAB_METRICAS = List.of(
            "Chave", "Valor"
    );
    private static final List<String> CAB_CONFIGURACOES = List.of(
            "Chave", "Valor", "Atualizado_Em"
    );

    private final Path caminhoArquivo;
    private final String senhaProtecao;
    private boolean desbloqueada = false;
    private String operadorAtual;

    // Espelhos em memoria da sessao ativa (limpos no logout)
    private final LinkedHashMap<String, CotacaoMaterial> cacheCotacoesMemoria = new LinkedHashMap<>();
    private final LinkedHashMap<String, String> timestampsCotacoesMemoria = new LinkedHashMap<>();
    private final LinkedHashMap<String, String> configuracoesMemoria = new LinkedHashMap<>();
    private final LinkedHashMap<String, String> timestampsConfiguracoesMemoria = new LinkedHashMap<>();

    public RepositorioPatioXlsx() {
        this(ConfiguracaoPersistencia.getCaminhoPlanilhaPatio(), ConfiguracaoPersistencia.getSenhaMestraPlanilha());
    }

    public RepositorioPatioXlsx(Path caminhoArquivo, String senhaProtecao) {
        this.caminhoArquivo = caminhoArquivo;
        this.senhaProtecao = senhaProtecao;
        boolean criadaAgora = garantirPlanilhaCriada();
        if (!criadaAgora) {
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "Planilha PatioPortuario.xlsx verificada",
                    "Arquivo existente: " + caminhoArquivo.getFileName()
                            + " · Travada em disco: " + (estaTravadaNoDisco() ? "Sim (AES-256-GCM)" : "Não")
                            + " · CRUD liberado: " + (desbloqueada ? "Sim" : "Não")
            );
        }
    }

    public Path getCaminhoArquivo() {
        return caminhoArquivo;
    }

    public boolean isDesbloqueada() {
        return desbloqueada;
    }

    public String getOperadorAtual() {
        return operadorAtual;
    }

    public boolean estaTravadaNoDisco() {
        try {
            return CriptografiaPlanilha.estaTravadaNoDisco(caminhoArquivo);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Verifica se PatioPortuario.xlsx ja existe. Se nao existir, cria automaticamente
     * com todas as 9 abas e cabecalhos, ja travada com a senha do codigo.
     * @return true se criou o arquivo agora; false se ja existia.
     */
    public boolean garantirPlanilhaCriada() {
        if (Files.exists(caminhoArquivo)) {
            return false;
        }
        try {
            LinkedHashMap<String, List<List<String>>> estruturaVazia = criarEstruturaAbasVazia();
            byte[] bytesXlsx = MotorXlsx.escreverParaBytes(estruturaVazia, senhaProtecao);
            CriptografiaPlanilha.gravarArquivoTravado(caminhoArquivo, bytesXlsx, senhaProtecao);
            this.desbloqueada = false;
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "Planilha PatioPortuario.xlsx criada automaticamente (9 abas)",
                    "Arquivo: " + caminhoArquivo.getFileName()
                            + " · Abas: Navios, Navios_Despachados, Cargas, Historico_Operacoes, APIs, "
                            + "Cotacoes_Cache, Auditoria, Metricas, Configuracoes · Travada (AES-256-GCM)"
            );
            return true;
        } catch (IOException e) {
            LoggerPorto.erro(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "Falha ao criar PatioPortuario.xlsx",
                    e.getMessage()
            );
            throw new RuntimeException("Falha ao criar a planilha inicial PatioPortuario.xlsx.", e);
        }
    }

    /**
     * Chamado automaticamente no LOGIN bem-sucedido:
     * destrava a planilha no disco usando a senha do codigo, migra abas ausentes se necessario e libera o CRUD.
     */
    public boolean desbloquearParaCrud(String matriculaOperador) {
        garantirPlanilhaCriada();
        try {
            CriptografiaPlanilha.destravarArquivo(caminhoArquivo, senhaProtecao);
            this.desbloqueada = true;
            this.operadorAtual = matriculaOperador;

            garantirEsquemaCompletoNaPlanilha();
            carregarMemoriasAuxiliaresDaPlanilha();

            if (matriculaOperador != null && !matriculaOperador.isBlank()) {
                definirConfiguracaoEmMemoria(CFG_ULTIMO_OPERADOR, matriculaOperador.trim());
            }

            AuditoriaPorto.registrarEventoSistema(
                    "PLANILHA",
                    "PatioPortuario.xlsx destravada para CRUD (operador " + (matriculaOperador != null ? matriculaOperador : "-") + ")",
                    "liberada"
            );
            LoggerPorto.seguranca(
                    CategoriaLog.SEGURANCA,
                    "RepositorioPatioXlsx",
                    "Planilha PatioPortuario.xlsx destravada para CRUD",
                    "Operador: " + (matriculaOperador != null ? matriculaOperador : "-")
                            + " · 9 abas Excel prontas · Criptografia AES-256-GCM aberta via senha interna · CRUD liberado",
                    true
            );
            return true;
        } catch (IOException e) {
            this.desbloqueada = false;
            LoggerPorto.erro(
                    CategoriaLog.SEGURANCA,
                    "RepositorioPatioXlsx",
                    "Erro ao destravar PatioPortuario.xlsx",
                    e.getMessage()
            );
            throw new RuntimeException("Erro ao destravar a planilha PatioPortuario.xlsx.", e);
        }
    }

    /**
     * Salva todo o estado atual do porto (9 abas) na planilha .xlsx e imediatamente trava novamente (LOGOUT).
     */
    public void salvarETravar(GestorPatio gestor, GerenciadorApisCotacao apiManager) {
        if (desbloqueada && gestor != null) {
            salvarEstadoCompleto(gestor, apiManager);
        }
        travarPlanilha();
    }

    /**
     * Chamado automaticamente no LOGOUT:
     * re-criptografa a planilha no disco com a senha do codigo e bloqueia qualquer CRUD.
     */
    public void travarPlanilha() {
        try {
            if (Files.exists(caminhoArquivo)) {
                CriptografiaPlanilha.travarArquivo(caminhoArquivo, senhaProtecao);
            }
            if (this.desbloqueada) {
                AuditoriaPorto.registrarEventoSistema(
                        "PLANILHA",
                        "PatioPortuario.xlsx travada e protegida por senha no logout",
                        "travada"
                );
            }
            LoggerPorto.seguranca(
                    CategoriaLog.SEGURANCA,
                    "RepositorioPatioXlsx",
                    "Planilha PatioPortuario.xlsx travada e criptografada",
                    "Proteção AES-256-GCM reaplicada em disco · CRUD bloqueado até próximo login",
                    true
            );
        } catch (IOException e) {
            LoggerPorto.erro(
                    CategoriaLog.SEGURANCA,
                    "RepositorioPatioXlsx",
                    "Erro ao travar PatioPortuario.xlsx",
                    e.getMessage()
            );
            throw new RuntimeException("Erro ao travar a planilha PatioPortuario.xlsx.", e);
        } finally {
            this.desbloqueada = false;
            this.operadorAtual = null;
            this.cacheCotacoesMemoria.clear();
            this.timestampsCotacoesMemoria.clear();
            this.configuracoesMemoria.clear();
            this.timestampsConfiguracoesMemoria.clear();
        }
    }

    // ==================== SINCRONIZACAO COMPLETA (ESTADO <-> .XLSX — 9 ABAS) ====================

    /**
     * Persiste o estado completo do terminal em TODAS as 9 abas:
     * Navios, Navios_Despachados, Cargas, Historico_Operacoes, APIs,
     * Cotacoes_Cache, Auditoria, Metricas e Configuracoes.
     */
    public void salvarEstadoCompleto(GestorPatio gestor, GerenciadorApisCotacao apiManager) {
        exigirDesbloqueada("salvarEstadoCompleto");
        if (gestor == null) {
            throw new IllegalArgumentException("GestorPatio nao pode ser nulo ao salvar.");
        }
        LinkedHashMap<String, List<List<String>>> abas = new LinkedHashMap<>();

        // 1. Aba Navios
        List<List<String>> linhasNavios = new ArrayList<>();
        linhasNavios.add(CAB_NAVIOS);
        for (Navio n : gestor.listarNaviosOrdenados()) {
            linhasNavios.add(navioParaLinha(n));
        }
        abas.put(ABA_NAVIOS, linhasNavios);

        // 2. Aba Navios_Despachados
        List<List<String>> linhasDespachados = new ArrayList<>();
        linhasDespachados.add(CAB_NAVIOS_DESPACHADOS);
        for (NavioDespachado nd : gestor.getHistoricoNaviosDespachados()) {
            linhasDespachados.add(navioDespachadoParaLinha(nd));
        }
        abas.put(ABA_NAVIOS_DESPACHADOS, linhasDespachados);

        // 3. Aba Cargas (a bordo dos navios + aguardando no patio)
        List<List<String>> linhasCargas = new ArrayList<>();
        linhasCargas.add(CAB_CARGAS);
        int cargasEmbarcadas = 0;
        for (Navio n : gestor.listarNaviosOrdenados()) {
            for (Carga c : n.getCargasNavio()) {
                linhasCargas.add(cargaParaLinha(c, n.getIdNavio()));
                cargasEmbarcadas++;
            }
        }
        int cargasPatio = 0;
        for (Carga c : gestor.listarCargasPatio()) {
            linhasCargas.add(cargaParaLinha(c, "PATIO"));
            cargasPatio++;
        }
        abas.put(ABA_CARGAS, linhasCargas);

        // 4. Aba Historico_Operacoes
        List<List<String>> linhasHistoricoOp = new ArrayList<>();
        linhasHistoricoOp.add(CAB_HISTORICO_OPERACOES);
        for (RegistroOperacao op : gestor.getHistoricoOperacoes()) {
            linhasHistoricoOp.add(operacaoParaLinha(op));
        }
        abas.put(ABA_HISTORICO_OPERACOES, linhasHistoricoOp);

        // 5. Aba APIs
        List<List<String>> linhasApis = new ArrayList<>();
        linhasApis.add(CAB_APIS);
        if (apiManager != null) {
            for (ProvedorApi api : apiManager.listarProvedores()) {
                linhasApis.add(apiParaLinha(api));
            }
        }
        abas.put(ABA_APIS, linhasApis);

        // 6. Aba Cotacoes_Cache (sincronizada diretamente com GerenciadorApisCotacao.exportarCacheCotacoes())
        LinkedHashMap<String, CotacaoMaterial> cotacoesConsolid = new LinkedHashMap<>();
        if (apiManager != null) {
            List<CotacaoMaterial> cacheApi = apiManager.exportarCacheCotacoes();
            if (!cacheApi.isEmpty()) {
                for (CotacaoMaterial cot : cacheApi) {
                    if (cot != null && cot.getCodigoCommodity() != null && !cot.getCodigoCommodity().isBlank()) {
                        cotacoesConsolid.put(cot.getCodigoCommodity(), cot);
                    }
                }
            } else if (!gestor.listarTodasCargasDoTerminal().isEmpty()) {
                cotacoesConsolid.putAll(cacheCotacoesMemoria);
            }
        } else {
            cotacoesConsolid.putAll(cacheCotacoesMemoria);
        }
        cacheCotacoesMemoria.clear();
        timestampsCotacoesMemoria.clear();
        for (CotacaoMaterial cot : cotacoesConsolid.values()) {
            cacheCotacoesMemoria.put(cot.getCodigoCommodity(), cot);
            timestampsCotacoesMemoria.put(cot.getCodigoCommodity(),
                    cot.getAtualizadoEm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }

        List<List<String>> linhasCotacoes = new ArrayList<>();
        linhasCotacoes.add(CAB_COTACOES_CACHE);
        for (CotacaoMaterial cot : cotacoesConsolid.values()) {
            linhasCotacoes.add(cotacaoParaLinha(cot));
        }
        abas.put(ABA_COTACOES_CACHE, linhasCotacoes);

        // 7. Aba Auditoria
        List<List<String>> linhasAuditoria = new ArrayList<>();
        linhasAuditoria.add(CAB_AUDITORIA);
        for (RegistroAuditoria reg : AuditoriaPorto.getExtratoAuditoria()) {
            linhasAuditoria.add(List.of(
                    reg.getDataHora().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    seguro(reg.getEvento()),
                    seguro(reg.getOperacao()),
                    formatarDouble(reg.getDeltaToneladas()),
                    seguro(reg.getDeltaTexto())
            ));
        }
        abas.put(ABA_AUDITORIA, linhasAuditoria);

        // 8. Aba Metricas globais
        List<List<String>> linhasMetricas = new ArrayList<>();
        linhasMetricas.add(CAB_METRICAS);
        linhasMetricas.add(List.of("transportadoPortoTotal", formatarDouble(AuditoriaPorto.getTransportadoPortoTotal())));
        linhasMetricas.add(List.of("naviosDespachadosTotal", String.valueOf(AuditoriaPorto.getNaviosDespachadosTotal())));
        linhasMetricas.add(List.of("estornosDescargaTotal", formatarDouble(AuditoriaPorto.getEstornosDescargaTotal())));
        linhasMetricas.add(List.of("bloqueiosMargemTotal", String.valueOf(AuditoriaPorto.getBloqueiosMargemTotal())));
        abas.put(ABA_METRICAS, linhasMetricas);

        // 9. Aba Configuracoes
        garantirConfiguracoesPadraoEmMemoria();
        definirConfiguracaoEmMemoria(CFG_MARGEM_SEGURA, formatarDouble(AuditoriaPorto.getMargemSegura()));
        if (apiManager != null && apiManager.getApiAtiva() != null) {
            definirConfiguracaoEmMemoria(CFG_CACHE_API_MINUTOS,
                    String.valueOf(apiManager.getApiAtiva().getIntervaloMinutos()));
        }
        if (operadorAtual != null && !operadorAtual.isBlank()) {
            definirConfiguracaoEmMemoria(CFG_ULTIMO_OPERADOR, operadorAtual);
        }
        List<List<String>> linhasConfig = construirLinhasConfiguracoesMemoria();
        abas.put(ABA_CONFIGURACOES, linhasConfig);

        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "Estado completo salvo em PatioPortuario.xlsx (9 abas)",
                String.format("Navios: %d · Despachados: %d · Cargas: %d (emb: %d, pátio: %d) · Operações: %d · "
                                + "APIs: %d · Cotações: %d · Auditoria: %d · Configs: %d",
                        linhasNavios.size() - 1, linhasDespachados.size() - 1,
                        cargasEmbarcadas + cargasPatio, cargasEmbarcadas, cargasPatio,
                        linhasHistoricoOp.size() - 1, linhasApis.size() - 1,
                        linhasCotacoes.size() - 1, linhasAuditoria.size() - 1, linhasConfig.size() - 1)
        );
    }

    /**
     * Carrega todo o estado salvo em PatioPortuario.xlsx (todas as 9 abas, retrocompativel
     * com planilhas antigas de 5 abas).
     */
    public void carregarEstadoCompleto(GestorPatio gestor, GerenciadorApisCotacao apiManager) {
        exigirDesbloqueada("carregarEstadoCompleto");
        if (gestor == null) {
            throw new IllegalArgumentException("GestorPatio nao pode ser nulo ao carregar.");
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();

        // 1. Reconstruir Navios
        Map<String, Navio> mapaNavios = new LinkedHashMap<>();
        List<List<String>> linhasNavios = abas.getOrDefault(ABA_NAVIOS, List.of());
        for (int i = 1; i < linhasNavios.size(); i++) {
            Navio n = linhaParaNavio(linhasNavios.get(i));
            if (n != null) {
                mapaNavios.put(n.getIdNavio(), n);
            }
        }

        // 2. Reconstruir Cargas (no patio ou nos poroes dos navios)
        List<Carga> cargasPatio = new ArrayList<>();
        int cargasEmbarcadas = 0;
        List<List<String>> linhasCargas = abas.getOrDefault(ABA_CARGAS, List.of());
        for (int i = 1; i < linhasCargas.size(); i++) {
            List<String> col = linhasCargas.get(i);
            Carga carga = linhaParaCarga(col);
            if (carga != null) {
                String local = valor(col, 7);
                if (!local.isBlank() && !"PATIO".equalsIgnoreCase(local) && mapaNavios.containsKey(local)) {
                    mapaNavios.get(local).adicionarCargaNavio(carga);
                    cargasEmbarcadas++;
                } else {
                    cargasPatio.add(carga);
                }
            }
        }
        gestor.restaurarEstado(new ArrayList<>(mapaNavios.values()), cargasPatio);

        // 3. Reconstruir Navios_Despachados (retrocompativel se aba ainda nao existir)
        List<NavioDespachado> despachados = new ArrayList<>();
        List<List<String>> linhasDespachados = abas.getOrDefault(ABA_NAVIOS_DESPACHADOS, List.of());
        for (int i = 1; i < linhasDespachados.size(); i++) {
            NavioDespachado nd = linhaParaNavioDespachado(linhasDespachados.get(i));
            if (nd != null) {
                despachados.add(nd);
            }
        }
        gestor.restaurarNaviosDespachados(despachados);

        // 4. Reconstruir Historico_Operacoes (retrocompativel)
        List<RegistroOperacao> historicoOp = new ArrayList<>();
        List<List<String>> linhasHistoricoOp = abas.getOrDefault(ABA_HISTORICO_OPERACOES, List.of());
        for (int i = 1; i < linhasHistoricoOp.size(); i++) {
            RegistroOperacao op = linhaParaOperacao(linhasHistoricoOp.get(i));
            if (op != null) {
                historicoOp.add(op);
            }
        }
        gestor.restaurarHistoricoOperacoes(historicoOp);

        // 5. Reconstruir APIs
        int apisRestauradas = 0;
        if (apiManager != null) {
            List<ProvedorApi> provedores = new ArrayList<>();
            List<List<String>> linhasApis = abas.getOrDefault(ABA_APIS, List.of());
            for (int i = 1; i < linhasApis.size(); i++) {
                ProvedorApi api = linhaParaApi(linhasApis.get(i));
                if (api != null) {
                    provedores.add(api);
                }
            }
            apisRestauradas = provedores.size();
            if (!provedores.isEmpty()) {
                apiManager.restaurarProvedores(provedores);
            }
        }

        // 6. Reconstruir Cotacoes_Cache em memoria e restaurar no GerenciadorApisCotacao (TTL preservado)
        carregarCotacoesCacheDeAbas(abas);
        if (apiManager != null && !cacheCotacoesMemoria.isEmpty()) {
            apiManager.restaurarCacheCotacoes(new ArrayList<>(cacheCotacoesMemoria.values()));
        }

        // 7. Reconstruir Auditoria e Metricas
        Map<String, String> metricas = new LinkedHashMap<>();
        List<List<String>> linhasMetricas = abas.getOrDefault(ABA_METRICAS, List.of());
        for (int i = 1; i < linhasMetricas.size(); i++) {
            String chave = valor(linhasMetricas.get(i), 0);
            String val = valor(linhasMetricas.get(i), 1);
            if (!chave.isBlank()) {
                metricas.put(chave, val);
            }
        }

        List<RegistroAuditoria> extrato = new ArrayList<>();
        List<List<String>> linhasAuditoria = abas.getOrDefault(ABA_AUDITORIA, List.of());
        for (int i = 1; i < linhasAuditoria.size(); i++) {
            List<String> col = linhasAuditoria.get(i);
            String dataIso = valor(col, 0);
            String evento = valor(col, 1);
            String operacao = valor(col, 2);
            double deltaTon = parseDouble(valor(col, 3), 0.0);
            String deltaTexto = valor(col, 4);
            if (!evento.isBlank() || !operacao.isBlank()) {
                LocalDateTime dt = parseDataHora(dataIso);
                extrato.add(RegistroAuditoria.reconstruir(dt, evento, operacao, deltaTon, deltaTexto));
            }
        }

        if (!metricas.isEmpty() || !extrato.isEmpty()) {
            AuditoriaPorto.restaurarEstado(
                    parseDouble(metricas.get("transportadoPortoTotal"), 0.0),
                    parseInt(metricas.get("naviosDespachadosTotal"), 0),
                    parseDouble(metricas.get("estornosDescargaTotal"), 0.0),
                    parseInt(metricas.get("bloqueiosMargemTotal"), 0),
                    extrato
            );
        }

        // 8. Reconstruir Configuracoes
        carregarConfiguracoesDeAbas(abas);

        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "Estado completo carregado de PatioPortuario.xlsx (9 abas)",
                String.format("Navios: %d · Despachados: %d · Cargas: %d (emb: %d, pátio: %d) · Operações: %d · "
                                + "APIs: %d · Cotações: %d · Auditoria: %d · Configs: %d",
                        mapaNavios.size(), despachados.size(), cargasEmbarcadas + cargasPatio.size(),
                        cargasEmbarcadas, cargasPatio.size(), historicoOp.size(), apisRestauradas,
                        cacheCotacoesMemoria.size(), extrato.size(), configuracoesMemoria.size())
        );
    }

    // ==================== CRUD INDIVIDUAL NA PLANILHA .XLSX ====================

    // --- NAVIOS ---

    public List<Navio> listarNaviosNaPlanilha() {
        exigirDesbloqueada("listarNaviosNaPlanilha");
        List<Navio> navios = new ArrayList<>();
        List<List<String>> linhas = lerTodasAbas().getOrDefault(ABA_NAVIOS, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            Navio n = linhaParaNavio(linhas.get(i));
            if (n != null) {
                navios.add(n);
            }
        }
        return navios;
    }

    public boolean salvarOuAtualizarNavio(Navio navio) {
        exigirDesbloqueada("salvarOuAtualizarNavio");
        if (navio == null || navio.getIdNavio() == null) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_NAVIOS, CAB_NAVIOS);
        List<String> novaLinha = navioParaLinha(navio);

        boolean atualizado = false;
        for (int i = 1; i < linhas.size(); i++) {
            if (navio.getIdNavio().equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.set(i, novaLinha);
                atualizado = true;
                break;
            }
        }
        if (!atualizado) {
            linhas.add(novaLinha);
        }
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                atualizado ? "CRUD Navio atualizado na planilha" : "CRUD Navio criado na planilha",
                String.format("%s (%s) · Capacidade: %.2f t · Berço: %s",
                        navio.getIdNavio(), navio.getNome(), navio.getCapacidadeTransporte(), navio.getBerco())
        );
        return true;
    }

    public boolean excluirNavioNaPlanilha(String idNavio) {
        exigirDesbloqueada("excluirNavioNaPlanilha");
        if (idNavio == null || idNavio.isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_NAVIOS, CAB_NAVIOS);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (idNavio.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Navio excluído da planilha",
                    "ID removido: " + idNavio
            );
        } else {
            LoggerPorto.alerta(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD exclusão de navio não encontrou registro",
                    "ID: " + idNavio
            );
        }
        return removido;
    }

    // --- NAVIOS DESPACHADOS ---

    public List<NavioDespachado> listarNaviosDespachadosNaPlanilha() {
        exigirDesbloqueada("listarNaviosDespachadosNaPlanilha");
        List<NavioDespachado> lista = new ArrayList<>();
        List<List<String>> linhas = lerTodasAbas().getOrDefault(ABA_NAVIOS_DESPACHADOS, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            NavioDespachado nd = linhaParaNavioDespachado(linhas.get(i));
            if (nd != null) {
                lista.add(nd);
            }
        }
        return lista;
    }

    public boolean registrarNavioDespachadoNaPlanilha(NavioDespachado registro) {
        exigirDesbloqueada("registrarNavioDespachadoNaPlanilha");
        if (registro == null || registro.getIdNavio().isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_NAVIOS_DESPACHADOS, CAB_NAVIOS_DESPACHADOS);
        linhas.add(navioDespachadoParaLinha(registro));
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "CRUD Navio despachado registrado em Navios_Despachados",
                String.format("%s (%s) · %.2f t · %d carga(s) · Operador: %s",
                        registro.getIdNavio(), registro.getNome(), registro.getPesoDespachado(),
                        registro.getQuantidadeCargas(), registro.getOperador())
        );
        return true;
    }

    public boolean excluirNavioDespachadoNaPlanilha(String idNavio) {
        exigirDesbloqueada("excluirNavioDespachadoNaPlanilha");
        if (idNavio == null || idNavio.isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_NAVIOS_DESPACHADOS, CAB_NAVIOS_DESPACHADOS);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (idNavio.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Registro removido de Navios_Despachados",
                    "ID_Navio removido: " + idNavio
            );
        }
        return removido;
    }

    // --- CARGAS ---

    public List<Carga> listarCargasNaPlanilha() {
        exigirDesbloqueada("listarCargasNaPlanilha");
        List<Carga> cargas = new ArrayList<>();
        List<List<String>> linhas = lerTodasAbas().getOrDefault(ABA_CARGAS, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            Carga c = linhaParaCarga(linhas.get(i));
            if (c != null) {
                cargas.add(c);
            }
        }
        return cargas;
    }

    public boolean salvarOuAtualizarCarga(Carga carga, String localizacao) {
        exigirDesbloqueada("salvarOuAtualizarCarga");
        if (carga == null || carga.getIdCarga() == null) {
            return false;
        }
        String local = (localizacao == null || localizacao.isBlank()) ? "PATIO" : localizacao.trim();
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_CARGAS, CAB_CARGAS);
        List<String> novaLinha = cargaParaLinha(carga, local);

        boolean atualizado = false;
        for (int i = 1; i < linhas.size(); i++) {
            if (carga.getIdCarga().equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.set(i, novaLinha);
                atualizado = true;
                break;
            }
        }
        if (!atualizado) {
            linhas.add(novaLinha);
        }
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                atualizado ? "CRUD Carga atualizada na planilha" : "CRUD Carga criada na planilha",
                String.format("%s (%s · %.2f t) · Local: %s",
                        carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(), local)
        );
        return true;
    }

    public boolean excluirCargaNaPlanilha(String idCarga) {
        exigirDesbloqueada("excluirCargaNaPlanilha");
        if (idCarga == null || idCarga.isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_CARGAS, CAB_CARGAS);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (idCarga.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Carga excluída da planilha",
                    "ID removido: " + idCarga
            );
        } else {
            LoggerPorto.alerta(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD exclusão de carga não encontrou registro",
                    "ID: " + idCarga
            );
        }
        return removido;
    }

    // --- HISTORICO DE OPERACOES ---

    public List<RegistroOperacao> listarHistoricoOperacoesNaPlanilha() {
        exigirDesbloqueada("listarHistoricoOperacoesNaPlanilha");
        List<RegistroOperacao> lista = new ArrayList<>();
        List<List<String>> linhas = lerTodasAbas().getOrDefault(ABA_HISTORICO_OPERACOES, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            RegistroOperacao op = linhaParaOperacao(linhas.get(i));
            if (op != null) {
                lista.add(op);
            }
        }
        return lista;
    }

    public boolean registrarOperacaoNaPlanilha(RegistroOperacao operacao) {
        exigirDesbloqueada("registrarOperacaoNaPlanilha");
        if (operacao == null || operacao.getIdOperacao().isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_HISTORICO_OPERACOES, CAB_HISTORICO_OPERACOES);
        linhas.add(operacaoParaLinha(operacao));
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "CRUD Operação registrada em Historico_Operacoes",
                String.format("%s [%s] · Carga: %s · %s -> %s (%.2f t)",
                        operacao.getIdOperacao(), operacao.getTipoOperacao(), operacao.getIdCarga(),
                        operacao.getOrigem(), operacao.getDestino(), operacao.getPesoToneladas())
        );
        return true;
    }

    public boolean excluirOperacaoNaPlanilha(String idOperacao) {
        exigirDesbloqueada("excluirOperacaoNaPlanilha");
        if (idOperacao == null || idOperacao.isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_HISTORICO_OPERACOES, CAB_HISTORICO_OPERACOES);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (idOperacao.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Operação excluída de Historico_Operacoes",
                    "ID_Op removido: " + idOperacao
            );
        }
        return removido;
    }

    // --- APIS ---

    public List<ProvedorApi> listarApisNaPlanilha() {
        exigirDesbloqueada("listarApisNaPlanilha");
        List<ProvedorApi> apis = new ArrayList<>();
        List<List<String>> linhas = lerTodasAbas().getOrDefault(ABA_APIS, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            ProvedorApi api = linhaParaApi(linhas.get(i));
            if (api != null) {
                apis.add(api);
            }
        }
        return apis;
    }

    public boolean salvarOuAtualizarApi(ProvedorApi api) {
        exigirDesbloqueada("salvarOuAtualizarApi");
        if (api == null || api.getIdApi() == null) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_APIS, CAB_APIS);
        List<String> novaLinha = apiParaLinha(api);

        boolean atualizado = false;
        for (int i = 1; i < linhas.size(); i++) {
            if (api.getIdApi().equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.set(i, novaLinha);
                atualizado = true;
                break;
            }
        }
        if (!atualizado) {
            linhas.add(novaLinha);
        }
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                atualizado ? "CRUD API atualizada na planilha" : "CRUD API criada na planilha",
                api.getIdApi() + " (" + api.getNome() + ") · Endpoint: " + api.getUrlEndpoint()
        );
        return true;
    }

    public boolean excluirApiNaPlanilha(String idApi) {
        exigirDesbloqueada("excluirApiNaPlanilha");
        if (idApi == null || idApi.isBlank()) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_APIS, CAB_APIS);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (idApi.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD API excluída da planilha",
                    "ID removido: " + idApi
            );
        } else {
            LoggerPorto.alerta(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD exclusão de API não encontrou registro",
                    "ID: " + idApi
            );
        }
        return removido;
    }

    // --- COTACOES CACHE ---

    public boolean salvarCacheCotacoes(List<CotacaoMaterial> cotacoes) {
        exigirDesbloqueada("salvarCacheCotacoes");
        if (cotacoes == null) {
            return false;
        }
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = new ArrayList<>();
        linhas.add(CAB_COTACOES_CACHE);

        cacheCotacoesMemoria.clear();
        timestampsCotacoesMemoria.clear();
        for (CotacaoMaterial cot : cotacoes) {
            if (cot != null && cot.getCodigoCommodity() != null && !cot.getCodigoCommodity().isBlank()) {
                String codigo = cot.getCodigoCommodity().trim();
                cacheCotacoesMemoria.put(codigo, cot);
                timestampsCotacoesMemoria.put(codigo,
                        cot.getAtualizadoEm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                linhas.add(cotacaoParaLinha(cot));
            }
        }
        abas.put(ABA_COTACOES_CACHE, linhas);
        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "Cache de cotações salvo em Cotacoes_Cache",
                "Commodities persistidas: " + cacheCotacoesMemoria.size()
        );
        return true;
    }

    public List<CotacaoMaterial> lerCacheCotacoes() {
        exigirDesbloqueada("lerCacheCotacoes");
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        carregarCotacoesCacheDeAbas(abas);
        return new ArrayList<>(cacheCotacoesMemoria.values());
    }

    public List<CotacaoMaterial> carregarCacheCotacoes() {
        return lerCacheCotacoes();
    }

    public boolean removerCotacaoCacheNaPlanilha(String codigoCommodity) {
        exigirDesbloqueada("removerCotacaoCacheNaPlanilha");
        if (codigoCommodity == null || codigoCommodity.isBlank()) {
            return false;
        }
        String alvo = codigoCommodity.trim();
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_COTACOES_CACHE, CAB_COTACOES_CACHE);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (alvo.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            cacheCotacoesMemoria.remove(alvo);
            timestampsCotacoesMemoria.remove(alvo);
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Cotação removida de Cotacoes_Cache",
                    "Commodity removida: " + alvo
            );
        }
        return removido;
    }

    // --- CONFIGURACOES ---

    public boolean salvarConfiguracao(String chave, String valor) {
        exigirDesbloqueada("salvarConfiguracao");
        if (chave == null || chave.isBlank()) {
            return false;
        }
        String chaveLimpa = chave.trim();
        String valorSeguro = seguro(valor).trim();
        String agoraIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_CONFIGURACOES, CAB_CONFIGURACOES);
        List<String> novaLinha = List.of(chaveLimpa, valorSeguro, agoraIso);

        boolean atualizado = false;
        for (int i = 1; i < linhas.size(); i++) {
            if (chaveLimpa.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.set(i, novaLinha);
                atualizado = true;
                break;
            }
        }
        if (!atualizado) {
            linhas.add(novaLinha);
        }
        configuracoesMemoria.put(chaveLimpa, valorSeguro);
        timestampsConfiguracoesMemoria.put(chaveLimpa, agoraIso);

        gravarAbas(abas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                atualizado ? "CRUD Configuração atualizada em Configuracoes" : "CRUD Configuração criada em Configuracoes",
                chaveLimpa + " = " + valorSeguro
        );
        return true;
    }

    public Map<String, String> lerConfiguracoes() {
        exigirDesbloqueada("lerConfiguracoes");
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        carregarConfiguracoesDeAbas(abas);
        return new LinkedHashMap<>(configuracoesMemoria);
    }

    public String obterConfiguracao(String chave, String valorPadrao) {
        if (chave == null || chave.isBlank()) {
            return valorPadrao;
        }
        Map<String, String> cfg = lerConfiguracoes();
        return cfg.getOrDefault(chave.trim(), valorPadrao);
    }

    public boolean removerConfiguracao(String chave) {
        exigirDesbloqueada("removerConfiguracao");
        if (chave == null || chave.isBlank()) {
            return false;
        }
        String alvo = chave.trim();
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        List<List<String>> linhas = garantirCabecalho(abas, ABA_CONFIGURACOES, CAB_CONFIGURACOES);
        boolean removido = false;
        for (int i = linhas.size() - 1; i >= 1; i--) {
            if (alvo.equalsIgnoreCase(valor(linhas.get(i), 0))) {
                linhas.remove(i);
                removido = true;
            }
        }
        if (removido) {
            configuracoesMemoria.remove(alvo);
            timestampsConfiguracoesMemoria.remove(alvo);
            gravarAbas(abas);
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioPatioXlsx",
                    "CRUD Configuração removida de Configuracoes",
                    "Chave removida: " + alvo
            );
        }
        return removido;
    }

    // ==================== RESUMO DA BASE EXCEL ====================

    /**
     * Retorna a contagem de registros em cada uma das 9 abas de PatioPortuario.xlsx
     * mais a contagem de operadores em Usuarios.xlsx.
     */
    public Map<String, Integer> obterResumoBaseExcel() {
        return obterResumoBaseExcel(null);
    }

    public Map<String, Integer> obterResumoBaseExcel(RepositorioUsuariosXlsx repositorioUsuarios) {
        exigirDesbloqueada("obterResumoBaseExcel");
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        LinkedHashMap<String, Integer> resumo = new LinkedHashMap<>();
        resumo.put(ABA_NAVIOS, contarLinhasDados(abas.get(ABA_NAVIOS)));
        resumo.put(ABA_NAVIOS_DESPACHADOS, contarLinhasDados(abas.get(ABA_NAVIOS_DESPACHADOS)));
        resumo.put(ABA_CARGAS, contarLinhasDados(abas.get(ABA_CARGAS)));
        resumo.put(ABA_HISTORICO_OPERACOES, contarLinhasDados(abas.get(ABA_HISTORICO_OPERACOES)));
        resumo.put(ABA_APIS, contarLinhasDados(abas.get(ABA_APIS)));
        resumo.put(ABA_COTACOES_CACHE, contarLinhasDados(abas.get(ABA_COTACOES_CACHE)));
        resumo.put(ABA_AUDITORIA, contarLinhasDados(abas.get(ABA_AUDITORIA)));
        resumo.put(ABA_METRICAS, contarLinhasDados(abas.get(ABA_METRICAS)));
        resumo.put(ABA_CONFIGURACOES, contarLinhasDados(abas.get(ABA_CONFIGURACOES)));
        resumo.put(RepositorioUsuariosXlsx.ABA_USUARIOS, contarUsuariosRelacionados(repositorioUsuarios));
        resumo.put(RepositorioUsuariosXlsx.ABA_TURNOS, contarTurnosRelacionados(repositorioUsuarios));

        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "Resumo da base Excel consolidado",
                resumo.toString()
        );
        return resumo;
    }

    private int contarTurnosRelacionados(RepositorioUsuariosXlsx repositorioUsuarios) {
        if (repositorioUsuarios != null) {
            return repositorioUsuarios.contarTurnos();
        }
        Path candidato = caminhoArquivo.getParent() != null
                ? caminhoArquivo.getParent().resolve(ConfiguracaoPersistencia.ARQUIVO_USUARIOS)
                : ConfiguracaoPersistencia.getCaminhoPlanilhaUsuarios();
        if (!Files.exists(candidato)) {
            candidato = ConfiguracaoPersistencia.getCaminhoPlanilhaUsuarios();
        }
        if (!Files.exists(candidato)) {
            return 0;
        }
        try {
            byte[] bytes = CriptografiaPlanilha.lerArquivoTravadoEmMemoria(candidato, senhaProtecao);
            LinkedHashMap<String, List<List<String>>> abasUsuarios = MotorXlsx.lerDeBytes(bytes);
            return contarLinhasDados(abasUsuarios.get(RepositorioUsuariosXlsx.ABA_TURNOS));
        } catch (Exception e) {
            return 0;
        }
    }

    private int contarUsuariosRelacionados(RepositorioUsuariosXlsx repositorioUsuarios) {
        if (repositorioUsuarios != null) {
            return repositorioUsuarios.contarUsuarios();
        }
        Path candidato = caminhoArquivo.getParent() != null
                ? caminhoArquivo.getParent().resolve(ConfiguracaoPersistencia.ARQUIVO_USUARIOS)
                : ConfiguracaoPersistencia.getCaminhoPlanilhaUsuarios();
        if (!Files.exists(candidato)) {
            candidato = ConfiguracaoPersistencia.getCaminhoPlanilhaUsuarios();
        }
        if (!Files.exists(candidato)) {
            return 0;
        }
        try {
            byte[] bytes = CriptografiaPlanilha.lerArquivoTravadoEmMemoria(candidato, senhaProtecao);
            LinkedHashMap<String, List<List<String>>> abasUsuarios = MotorXlsx.lerDeBytes(bytes);
            return contarLinhasDados(abasUsuarios.get(RepositorioUsuariosXlsx.ABA_USUARIOS));
        } catch (Exception e) {
            return 0;
        }
    }

    private static int contarLinhasDados(List<List<String>> linhas) {
        if (linhas == null || linhas.size() <= 1) {
            return 0;
        }
        return linhas.size() - 1;
    }

    // ==================== CONVERSORES E APOIO INTERNO ====================

    private void exigirDesbloqueada(String operacao) {
        if (!desbloqueada) {
            LoggerPorto.seguranca(
                    CategoriaLog.SEGURANCA,
                    "RepositorioPatioXlsx",
                    "Tentativa de CRUD bloqueada (planilha travada)",
                    "Operação recusada: " + operacao + " · PatioPortuario.xlsx exige login para destravar",
                    false
            );
            throw new IllegalStateException(
                    "Planilha PatioPortuario.xlsx travada! Faça login no sistema para liberar as operacoes de CRUD."
            );
        }
    }

    private void garantirEsquemaCompletoNaPlanilha() {
        LinkedHashMap<String, List<List<String>>> existentes = lerTodasAbas();
        List<String> ordemOficial = List.of(
                ABA_NAVIOS,
                ABA_NAVIOS_DESPACHADOS,
                ABA_CARGAS,
                ABA_HISTORICO_OPERACOES,
                ABA_APIS,
                ABA_COTACOES_CACHE,
                ABA_AUDITORIA,
                ABA_METRICAS,
                ABA_CONFIGURACOES
        );

        boolean faltouAba = false;
        for (String aba : ordemOficial) {
            if (!existentes.containsKey(aba) || existentes.get(aba).isEmpty()) {
                faltouAba = true;
                break;
            }
        }
        List<List<String>> cargasExistentes = existentes.get(ABA_CARGAS);
        boolean precisaExpandirCabecalhoCargas = cargasExistentes != null
                && !cargasExistentes.isEmpty()
                && cargasExistentes.get(0).size() < CAB_CARGAS.size();

        if (!faltouAba && !precisaExpandirCabecalhoCargas) {
            return;
        }

        LinkedHashMap<String, List<List<String>>> migradas = new LinkedHashMap<>();
        migradas.put(ABA_NAVIOS, obterOuInicializarAba(existentes, ABA_NAVIOS, CAB_NAVIOS));
        migradas.put(ABA_NAVIOS_DESPACHADOS, obterOuInicializarAba(existentes, ABA_NAVIOS_DESPACHADOS, CAB_NAVIOS_DESPACHADOS));
        List<List<String>> abaCargasMigrada = obterOuInicializarAba(existentes, ABA_CARGAS, CAB_CARGAS);
        if (!abaCargasMigrada.isEmpty() && abaCargasMigrada.get(0).size() < CAB_CARGAS.size()) {
            List<List<String>> normalizada = new ArrayList<>();
            normalizada.add(CAB_CARGAS);
            for (int i = 1; i < abaCargasMigrada.size(); i++) {
                List<String> col = abaCargasMigrada.get(i);
                normalizada.add(List.of(
                        valor(col, 0), valor(col, 1), valor(col, 2), valor(col, 3),
                        valor(col, 4), valor(col, 5), valor(col, 6), valor(col, 7),
                        valor(col, 8), valor(col, 9)
                ));
            }
            abaCargasMigrada = normalizada;
        }
        migradas.put(ABA_CARGAS, abaCargasMigrada);
        migradas.put(ABA_HISTORICO_OPERACOES, obterOuInicializarAba(existentes, ABA_HISTORICO_OPERACOES, CAB_HISTORICO_OPERACOES));
        migradas.put(ABA_APIS, obterOuInicializarAba(existentes, ABA_APIS, CAB_APIS));
        migradas.put(ABA_COTACOES_CACHE, obterOuInicializarAba(existentes, ABA_COTACOES_CACHE, CAB_COTACOES_CACHE));
        migradas.put(ABA_AUDITORIA, obterOuInicializarAba(existentes, ABA_AUDITORIA, CAB_AUDITORIA));
        migradas.put(ABA_METRICAS, obterOuInicializarAba(existentes, ABA_METRICAS, CAB_METRICAS));

        List<List<String>> cfg = existentes.get(ABA_CONFIGURACOES);
        if (cfg == null || cfg.isEmpty()) {
            migradas.put(ABA_CONFIGURACOES, criarLinhasConfiguracoesPadrao());
        } else {
            migradas.put(ABA_CONFIGURACOES, cfg);
        }

        gravarAbas(migradas);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioPatioXlsx",
                "Planilha PatioPortuario.xlsx migrada automaticamente para 9 abas",
                "Novas abas garantidas sem perda de dados: Navios_Despachados, Historico_Operacoes, Cotacoes_Cache, Configuracoes"
        );
    }

    private List<List<String>> obterOuInicializarAba(LinkedHashMap<String, List<List<String>>> existentes,
                                                     String nomeAba, List<String> cabecalho) {
        List<List<String>> linhas = existentes.get(nomeAba);
        if (linhas == null || linhas.isEmpty()) {
            return new ArrayList<>(List.of(cabecalho));
        }
        return linhas;
    }

    private void carregarMemoriasAuxiliaresDaPlanilha() {
        LinkedHashMap<String, List<List<String>>> abas = lerTodasAbas();
        carregarCotacoesCacheDeAbas(abas);
        carregarConfiguracoesDeAbas(abas);
    }

    private void carregarCotacoesCacheDeAbas(LinkedHashMap<String, List<List<String>>> abas) {
        cacheCotacoesMemoria.clear();
        timestampsCotacoesMemoria.clear();
        List<List<String>> linhas = abas.getOrDefault(ABA_COTACOES_CACHE, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            List<String> col = linhas.get(i);
            CotacaoMaterial cot = linhaParaCotacao(col);
            if (cot != null) {
                cacheCotacoesMemoria.put(cot.getCodigoCommodity(), cot);
                String dataConsulta = valor(col, 5);
                if (!dataConsulta.isBlank()) {
                    timestampsCotacoesMemoria.put(cot.getCodigoCommodity(), dataConsulta);
                }
            }
        }
    }

    private void carregarConfiguracoesDeAbas(LinkedHashMap<String, List<List<String>>> abas) {
        configuracoesMemoria.clear();
        timestampsConfiguracoesMemoria.clear();
        List<List<String>> linhas = abas.getOrDefault(ABA_CONFIGURACOES, List.of());
        for (int i = 1; i < linhas.size(); i++) {
            List<String> col = linhas.get(i);
            String chave = valor(col, 0);
            String val = valor(col, 1);
            String atualizadoEm = valor(col, 2);
            if (!chave.isBlank()) {
                configuracoesMemoria.put(chave, val);
                if (!atualizadoEm.isBlank()) {
                    timestampsConfiguracoesMemoria.put(chave, atualizadoEm);
                }
            }
        }
        garantirConfiguracoesPadraoEmMemoria();
    }

    private void garantirConfiguracoesPadraoEmMemoria() {
        String agoraIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        configuracoesMemoria.putIfAbsent(CFG_ESCOPO_DASHBOARD_PADRAO, "TODOS");
        timestampsConfiguracoesMemoria.putIfAbsent(CFG_ESCOPO_DASHBOARD_PADRAO, agoraIso);

        configuracoesMemoria.putIfAbsent(CFG_MARGEM_SEGURA, formatarDouble(AuditoriaPorto.getMargemSegura()));
        timestampsConfiguracoesMemoria.putIfAbsent(CFG_MARGEM_SEGURA, agoraIso);

        configuracoesMemoria.putIfAbsent(CFG_CACHE_API_MINUTOS, "15");
        timestampsConfiguracoesMemoria.putIfAbsent(CFG_CACHE_API_MINUTOS, agoraIso);

        configuracoesMemoria.putIfAbsent(CFG_ULTIMO_OPERADOR, operadorAtual != null ? operadorAtual : "SISTEMA");
        timestampsConfiguracoesMemoria.putIfAbsent(CFG_ULTIMO_OPERADOR, agoraIso);
    }

    private void definirConfiguracaoEmMemoria(String chave, String valor) {
        configuracoesMemoria.put(chave, seguro(valor));
        timestampsConfiguracoesMemoria.put(chave, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    private List<List<String>> construirLinhasConfiguracoesMemoria() {
        List<List<String>> linhas = new ArrayList<>();
        linhas.add(CAB_CONFIGURACOES);
        String agoraIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        for (Map.Entry<String, String> e : configuracoesMemoria.entrySet()) {
            linhas.add(List.of(
                    seguro(e.getKey()),
                    seguro(e.getValue()),
                    timestampsConfiguracoesMemoria.getOrDefault(e.getKey(), agoraIso)
            ));
        }
        return linhas;
    }

    private List<List<String>> criarLinhasConfiguracoesPadrao() {
        String agoraIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        List<List<String>> linhas = new ArrayList<>();
        linhas.add(CAB_CONFIGURACOES);
        linhas.add(List.of(CFG_ESCOPO_DASHBOARD_PADRAO, "TODOS", agoraIso));
        linhas.add(List.of(CFG_MARGEM_SEGURA, formatarDouble(AuditoriaPorto.getMargemSegura()), agoraIso));
        linhas.add(List.of(CFG_CACHE_API_MINUTOS, "15", agoraIso));
        linhas.add(List.of(CFG_ULTIMO_OPERADOR, "SISTEMA", agoraIso));
        return linhas;
    }

    private LinkedHashMap<String, List<List<String>>> lerTodasAbas() {
        try {
            return MotorXlsx.lerArquivo(caminhoArquivo);
        } catch (IOException e) {
            throw new RuntimeException("Erro ao ler dados da planilha PatioPortuario.xlsx.", e);
        }
    }

    private void gravarAbas(LinkedHashMap<String, List<List<String>>> abas) {
        try {
            MotorXlsx.escreverArquivo(caminhoArquivo, abas, senhaProtecao);
        } catch (IOException e) {
            throw new RuntimeException("Erro ao gravar dados na planilha PatioPortuario.xlsx.", e);
        }
    }

    private LinkedHashMap<String, List<List<String>>> criarEstruturaAbasVazia() {
        LinkedHashMap<String, List<List<String>>> abas = new LinkedHashMap<>();
        abas.put(ABA_NAVIOS, new ArrayList<>(List.of(CAB_NAVIOS)));
        abas.put(ABA_NAVIOS_DESPACHADOS, new ArrayList<>(List.of(CAB_NAVIOS_DESPACHADOS)));
        abas.put(ABA_CARGAS, new ArrayList<>(List.of(CAB_CARGAS)));
        abas.put(ABA_HISTORICO_OPERACOES, new ArrayList<>(List.of(CAB_HISTORICO_OPERACOES)));
        abas.put(ABA_APIS, new ArrayList<>(List.of(CAB_APIS)));
        abas.put(ABA_COTACOES_CACHE, new ArrayList<>(List.of(CAB_COTACOES_CACHE)));
        abas.put(ABA_AUDITORIA, new ArrayList<>(List.of(CAB_AUDITORIA)));
        abas.put(ABA_METRICAS, new ArrayList<>(List.of(CAB_METRICAS)));
        abas.put(ABA_CONFIGURACOES, criarLinhasConfiguracoesPadrao());
        return abas;
    }

    private List<List<String>> garantirCabecalho(LinkedHashMap<String, List<List<String>>> abas,
                                                 String nomeAba, List<String> cabecalho) {
        List<List<String>> linhas = abas.computeIfAbsent(nomeAba, k -> new ArrayList<>());
        if (linhas.isEmpty()) {
            linhas.add(cabecalho);
        }
        return linhas;
    }

    private List<String> navioParaLinha(Navio n) {
        return List.of(
                seguro(n.getIdNavio()),
                String.valueOf(n.getNumeroSequencial()),
                seguro(n.getNome()),
                formatarDouble(n.getCapacidadeTransporte()),
                seguro(n.getCorCascoHex()),
                seguro(n.getCorChamineHex()),
                seguro(n.getBerco()),
                String.valueOf(n.isIdVerticalPopa())
        );
    }

    private Navio linhaParaNavio(List<String> col) {
        String id = valor(col, 0);
        String nome = valor(col, 2);
        if (id.isBlank() || nome.isBlank()) {
            return null;
        }
        int seq = parseInt(valor(col, 1), 0);
        double cap = parseDouble(valor(col, 3), 1000.0);
        String corCasco = valor(col, 4);
        String corChamine = valor(col, 5);
        String berco = valor(col, 6);
        boolean idVertical = Boolean.parseBoolean(valor(col, 7));
        return Navio.reconstruir(id, seq, nome, cap, corCasco, corChamine, berco, idVertical);
    }

    private List<String> navioDespachadoParaLinha(NavioDespachado nd) {
        return List.of(
                seguro(nd.getIdNavio()),
                seguro(nd.getNome()),
                seguro(nd.getBerco()),
                formatarDouble(nd.getCapacidadeTransporte()),
                formatarDouble(nd.getPesoDespachado()),
                String.valueOf(nd.getQuantidadeCargas()),
                seguro(nd.getCargasResumo()),
                seguro(nd.getOperador()),
                nd.getDataHoraDespacho().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );
    }

    private NavioDespachado linhaParaNavioDespachado(List<String> col) {
        String id = valor(col, 0);
        String nome = valor(col, 1);
        if (id.isBlank() || nome.isBlank()) {
            return null;
        }
        String berco = valor(col, 2);
        double capacidade = parseDouble(valor(col, 3), 0.0);
        double pesoDespachado = parseDouble(valor(col, 4), 0.0);
        int qtdCargas = parseInt(valor(col, 5), 0);
        String cargasResumo = valor(col, 6);
        String operador = valor(col, 7);
        LocalDateTime dataDespacho = parseDataHora(valor(col, 8));
        return NavioDespachado.reconstruir(
                id, nome, berco, capacidade, pesoDespachado, qtdCargas, cargasResumo, operador, dataDespacho
        );
    }

    private List<String> cargaParaLinha(Carga c, String localizacao) {
        String precoManualStr = (c.getPrecoManualTonelada() != null && c.getPrecoManualTonelada() > 0)
                ? formatarDouble(c.getPrecoManualTonelada())
                : "";
        return List.of(
                seguro(c.getIdCarga()),
                seguro(c.getDescricaoCarga()),
                formatarDouble(c.getPesoCarga()),
                String.valueOf(c.isPerigosa()),
                seguro(c.getCorHex()),
                seguro(c.getEtiqueta()),
                seguro(c.getCodigoCommodity()),
                seguro(localizacao),
                precoManualStr,
                seguro(c.getTickerCustomizado())
        );
    }

    private Carga linhaParaCarga(List<String> col) {
        String id = valor(col, 0);
        String desc = valor(col, 1);
        if (id.isBlank() || desc.isBlank()) {
            return null;
        }
        double peso = parseDouble(valor(col, 2), 1.0);
        boolean perigosa = Boolean.parseBoolean(valor(col, 3));
        String cor = valor(col, 4);
        String etiqueta = valor(col, 5);
        String commodity = valor(col, 6);
        // Retrocompatibilidade: planilhas antigas de 8 colunas retornam "" para indices 8 e 9
        String precoManualRaw = valor(col, 8);
        Double precoManual = null;
        if (!precoManualRaw.isBlank()) {
            double parsed = parseDouble(precoManualRaw, -1.0);
            if (parsed > 0) {
                precoManual = parsed;
            }
        }
        String tickerCustom = valor(col, 9);
        return Carga.reconstruir(id, desc, peso, perigosa, cor, etiqueta, commodity, precoManual, tickerCustom);
    }

    private List<String> operacaoParaLinha(RegistroOperacao op) {
        return List.of(
                seguro(op.getIdOperacao()),
                op.getDataHora().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                seguro(op.getTipoOperacao()),
                seguro(op.getIdCarga()),
                seguro(op.getOrigem()),
                seguro(op.getDestino()),
                formatarDouble(op.getPesoToneladas()),
                seguro(op.getOperador()),
                seguro(op.getResumo())
        );
    }

    private RegistroOperacao linhaParaOperacao(List<String> col) {
        String idOp = valor(col, 0);
        String tipo = valor(col, 2);
        if (idOp.isBlank() && tipo.isBlank()) {
            return null;
        }
        LocalDateTime dt = parseDataHora(valor(col, 1));
        String idCarga = valor(col, 3);
        String origem = valor(col, 4);
        String destino = valor(col, 5);
        double peso = parseDouble(valor(col, 6), 0.0);
        String operador = valor(col, 7);
        String resumo = valor(col, 8);
        return RegistroOperacao.reconstruir(idOp, dt, tipo, idCarga, origem, destino, peso, operador, resumo);
    }

    private List<String> apiParaLinha(ProvedorApi api) {
        String ultimaSinc = api.getUltimaSincronizacao() != null
                ? api.getUltimaSincronizacao().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                : "";
        return List.of(
                seguro(api.getIdApi()),
                seguro(api.getNome()),
                seguro(api.getUrlEndpoint()),
                seguro(api.getTokenBearer()),
                api.getUnidadePreco() != null ? api.getUnidadePreco().name() : UnidadePreco.REAIS_POR_TONELADA.name(),
                seguro(api.getCampoJsonValor()),
                String.valueOf(api.getIntervaloMinutos()),
                String.valueOf(api.isAtiva()),
                String.valueOf(api.isConectada()),
                ultimaSinc,
                String.valueOf(api.getUltimaLatenciaMs())
        );
    }

    private ProvedorApi linhaParaApi(List<String> col) {
        String id = valor(col, 0);
        String nome = valor(col, 1);
        String url = valor(col, 2);
        if (id.isBlank() || nome.isBlank() || url.isBlank()) {
            return null;
        }
        String token = valor(col, 3);
        UnidadePreco unidade = parseUnidade(valor(col, 4));
        String campoJson = valor(col, 5);
        int intervalo = parseInt(valor(col, 6), 15);
        boolean ativa = Boolean.parseBoolean(valor(col, 7));
        boolean conectada = Boolean.parseBoolean(valor(col, 8));
        LocalDateTime sinc = parseDataHoraOpcional(valor(col, 9));
        long latencia = parseLong(valor(col, 10), 0L);
        return ProvedorApi.reconstruir(id, nome, url, token, unidade, campoJson, intervalo, ativa, conectada, sinc, latencia);
    }

    private List<String> cotacaoParaLinha(CotacaoMaterial cot) {
        String dataConsulta = timestampsCotacoesMemoria.getOrDefault(
                cot.getCodigoCommodity(),
                cot.getAtualizadoEm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );
        return List.of(
                seguro(cot.getCodigoCommodity()),
                seguro(cot.getNomeExibicao()),
                formatarDouble(cot.getPrecoPorToneladaBrl()),
                formatarDoubleQuatroCasas(cot.getPrecoPorQuiloBrl()),
                seguro(cot.getFonteApi()),
                dataConsulta
        );
    }

    private CotacaoMaterial linhaParaCotacao(List<String> col) {
        String codigo = valor(col, 0);
        if (codigo.isBlank()) {
            return null;
        }
        String nome = valor(col, 1);
        if (nome.isBlank()) {
            nome = codigo;
        }
        double precoTonelada = parseDouble(valor(col, 2), 0.0);
        String fonte = valor(col, 4);
        if (fonte.isBlank()) {
            fonte = "Cache Excel";
        }
        LocalDateTime dataConsulta = parseDataHora(valor(col, 5));
        String fonteLower = fonte.toLowerCase(Locale.ROOT);
        boolean commodityReconhecida = CatalogoCommoditiesGratuitas.possuiCommodityReconhecida(codigo);
        boolean fonteLegadaGenerica = !commodityReconhecida
                && (fonteLower.contains("referência") || fonteLower.contains("referencia")
                    || fonteLower.contains("índice usd") || fonteLower.contains("indice usd")
                    || fonteLower.contains("índice porto") || fonteLower.contains("indice porto")
                    || fonteLower.contains("cache"));
        boolean semCotacao = fonteLower.contains("sem cotação automática")
                || fonteLower.contains("sem cotacao automatica")
                || fonteLegadaGenerica
                || (precoTonelada <= 0 && !commodityReconhecida);
        boolean origemOnline = !semCotacao
                && !fonteLower.contains("referência local")
                && !fonteLower.contains("referencia local")
                && !fonteLower.contains("offline")
                && !fonteLower.contains("cache excel");
        return new CotacaoMaterial(codigo, nome, semCotacao ? 0.0 : precoTonelada,
                semCotacao ? Api.GerenciadorApisCotacao.FONTE_SEM_COTACAO : fonte,
                dataConsulta, origemOnline, "", semCotacao);
    }

    private static UnidadePreco parseUnidade(String texto) {
        try {
            return UnidadePreco.valueOf(texto.trim());
        } catch (Exception e) {
            return UnidadePreco.REAIS_POR_TONELADA;
        }
    }

    private static LocalDateTime parseDataHora(String iso) {
        LocalDateTime dt = parseDataHoraOpcional(iso);
        return dt != null ? dt : LocalDateTime.now();
    }

    private static LocalDateTime parseDataHoraOpcional(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(iso.trim(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (Exception e) {
            return null;
        }
    }

    private static String formatarDouble(double valor) {
        return String.format(Locale.US, "%.2f", valor);
    }

    private static String formatarDoubleQuatroCasas(double valor) {
        return String.format(Locale.US, "%.4f", valor);
    }

    private static double parseDouble(String s, double padrao) {
        if (s == null || s.isBlank()) return padrao;
        try {
            return Double.parseDouble(s.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return padrao;
        }
    }

    private static int parseInt(String s, int padrao) {
        if (s == null || s.isBlank()) return padrao;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return padrao;
        }
    }

    private static long parseLong(String s, long padrao) {
        if (s == null || s.isBlank()) return padrao;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return padrao;
        }
    }

    private static String valor(List<String> colunas, int idx) {
        return (colunas != null && idx < colunas.size() && colunas.get(idx) != null)
                ? colunas.get(idx).trim()
                : "";
    }

    private static String seguro(String s) {
        return s == null ? "" : s;
    }
}
