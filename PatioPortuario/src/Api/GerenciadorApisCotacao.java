package Api;

import Gerenciadoras.GestorPatio;
import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gerenciador de APIs de cotacao SOB DEMANDA com cache inteligente por TTL.
 *
 * Regra de leveza operacional:
 * - Nunca baixa precos de commodities que nao existem no terminal.
 * - Se o operador cadastrou apenas ARROZ, consulta somente ARROZ (ex.: ZR=F no Yahoo Finance).
 * - Respeita o TTL (intervaloMinutos) da API ativa: dentro da validade, reutiliza o cache (0 chamadas HTTP).
 * - Ao cadastrar uma commodity nova (ex.: CAFE), consulta SOMENTE o CAFE novo mantendo ARROZ do cache.
 */
public class GerenciadorApisCotacao {
    public static final String FONTE_SEM_COTACAO = ClienteHttpCotacao.FONTE_SEM_COTACAO;

    private final Map<String, ProvedorApi> provedores = new LinkedHashMap<>();
    private final Map<String, CotacaoMaterial> cacheCotacoes = new LinkedHashMap<>();
    private final ClienteHttpCotacao clienteHttp;
    private String idApiAtiva;
    private String idApiDoCache;
    private int ultimasConsultasHttp = 0;
    private int ultimosAcertosCache = 0;

    public GerenciadorApisCotacao() {
        this.clienteHttp = new ClienteHttpCotacao();
        inicializarProvedoresPadrao();
    }

    private void inicializarProvedoresPadrao() {
        // 1. ATIVA por padrao: 100% gratuita, sem chave, puxa SOMENTE o ticker de cada material cadastrado!
        ProvedorApi yahooGratuito = new ProvedorApi(
                "Yahoo Finance Commodities + AwesomeAPI (Grátis · Sob Demanda)",
                ClienteHttpCotacao.URL_YAHOO_TEMPLATE,
                "",
                UnidadePreco.REAIS_POR_TONELADA,
                "chart.result[0].meta.regularMarketPrice",
                15
        );
        // 2. 100% gratuita, sem chave: cambio USD/BRL em tempo real do Brasil + indice commodities
        ProvedorApi awesomeApi = new ProvedorApi(
                "AwesomeAPI Câmbio USD/BRL + Índice Commodities BR (Grátis)",
                ClienteHttpCotacao.URL_AWESOME_USD_BRL,
                "",
                UnidadePreco.REAIS_POR_TONELADA,
                "USDBRL.bid",
                15
        );
        // 3. 100% gratuita, oficial Gov.br: Banco Central SGS Serie 1 (PTAX/Dolar) + Tabela Porto PSC
        ProvedorApi bcbOficial = new ProvedorApi(
                "Banco Central PTAX/SGS + Tabela Porto PSC (Grátis · Gov.br)",
                ClienteHttpCotacao.URL_BCB_SGS_USD,
                "",
                UnidadePreco.REAIS_POR_TONELADA,
                "valor",
                30
        );

        provedores.put(yahooGratuito.getIdApi(), yahooGratuito);
        provedores.put(awesomeApi.getIdApi(), awesomeApi);
        provedores.put(bcbOficial.getIdApi(), bcbOficial);
        ativarApiInterno(yahooGratuito.getIdApi(), false);

        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "Provedores gratuitos de cotação sob demanda inicializados",
                provedores.size() + " provedores gratuitos (sem chave) · API ativa: "
                        + yahooGratuito.getNome() + " (" + yahooGratuito.getIdApi() + ")"
        );
    }

    // Cadastra uma nova API personalizada (tela 11 - APIs de Cotacao)
    public ProvedorApi cadastrarApi(String nome, String urlEndpoint, String tokenBearer,
                                    UnidadePreco unidadePreco, String campoJsonValor, int intervaloMinutos) {
        if (nome == null || nome.isBlank() || urlEndpoint == null || urlEndpoint.isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Cadastro de API recusado",
                    "Nome ou URL do endpoint ausente"
            );
            return null;
        }
        ProvedorApi nova = new ProvedorApi(nome, urlEndpoint, tokenBearer, unidadePreco, campoJsonValor, intervaloMinutos);
        provedores.put(nova.getIdApi(), nova);
        if (idApiAtiva == null) {
            ativarApiInterno(nova.getIdApi(), false);
        }
        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "Nova API de cotação cadastrada",
                nova.getIdApi() + " (" + nova.getNome() + ") · Endpoint: " + nova.getUrlEndpoint()
                        + " · Intervalo TTL: " + nova.getIntervaloMinutos() + " min"
        );
        return nova;
    }

    public boolean ativarApi(String idApi) {
        return ativarApiInterno(idApi, true);
    }

    private boolean ativarApiInterno(String idApi, boolean registrarLog) {
        if (idApi == null || !provedores.containsKey(idApi)) {
            if (registrarLog) {
                LoggerPorto.alerta(
                        CategoriaLog.API_COTACAO,
                        "GerenciadorApisCotacao",
                        "Troca de API ativa falhou",
                        "Provedor não encontrado: " + idApi
                );
            }
            return false;
        }
        for (ProvedorApi p : provedores.values()) {
            p.setAtiva(false);
        }
        ProvedorApi selecionada = provedores.get(idApi);
        selecionada.setAtiva(true);
        boolean trocouApi = !idApi.equals(this.idApiAtiva);
        this.idApiAtiva = idApi;
        if (trocouApi) {
            // Ao trocar de provedor, invalida o cache do provedor anterior para puxar da nova fonte
            cacheCotacoes.clear();
            idApiDoCache = idApi;
        }
        if (registrarLog) {
            LoggerPorto.api(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "API ativa de cotação alterada",
                    selecionada.getIdApi() + " (" + selecionada.getNome() + ") · Endpoint: " + selecionada.getUrlEndpoint()
            );
        }
        return true;
    }

    public boolean removerApi(String idApi) {
        if (idApi == null || !provedores.containsKey(idApi) || provedores.size() <= 1) {
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Remoção de API recusada",
                    "ID inválido ou tentativa de remover a última API restante (" + idApi + ")"
            );
            return false;
        }
        ProvedorApi removida = provedores.remove(idApi);
        if (idApi.equals(idApiAtiva)) {
            String primeiroId = provedores.keySet().iterator().next();
            ativarApiInterno(primeiroId, false);
        }
        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "API de cotação removida",
                idApi + " (" + removida.getNome() + ") · Nova API ativa: " + idApiAtiva
        );
        return true;
    }

    public boolean testarConexaoApi(String idApi) {
        ProvedorApi provedor = provedores.get(idApi);
        if (provedor == null) {
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Teste de conexão recusado",
                    "Provedor não encontrado: " + idApi
            );
            return false;
        }
        return clienteHttp.testarConexao(provedor);
    }

    public ProvedorApi getApiAtiva() {
        return idApiAtiva != null ? provedores.get(idApiAtiva) : null;
    }

    public List<ProvedorApi> listarProvedores() {
        return new ArrayList<>(provedores.values());
    }

    public ClienteHttpCotacao getClienteHttp() {
        return clienteHttp;
    }

    public long getTotalRequisicoesHttpSessao() {
        return clienteHttp.getTotalRequisicoesHttp();
    }

    public int getUltimasConsultasHttp() {
        return ultimasConsultasHttp;
    }

    public int getUltimosAcertosCache() {
        return ultimosAcertosCache;
    }

    public void restaurarProvedores(List<ProvedorApi> listaProvedores) {
        if (listaProvedores == null || listaProvedores.isEmpty()) {
            return;
        }
        boolean temProvedorRealGratuito = false;
        boolean temProvedorLegadoFicticio = false;
        List<ProvedorApi> personalizadosValidos = new ArrayList<>();
        for (ProvedorApi p : listaProvedores) {
            if (p == null || p.getIdApi() == null) {
                continue;
            }
            if (ehProvedorGratuitoReal(p)) {
                temProvedorRealGratuito = true;
            } else if (ehProvedorLegadoFicticio(p)) {
                temProvedorLegadoFicticio = true;
            } else {
                personalizadosValidos.add(p);
            }
        }

        if (!temProvedorRealGratuito && temProvedorLegadoFicticio) {
            provedores.clear();
            cacheCotacoes.clear();
            idApiAtiva = null;
            idApiDoCache = null;
            inicializarProvedoresPadrao();
            for (ProvedorApi custom : personalizadosValidos) {
                if (!provedores.containsKey(custom.getIdApi())) {
                    custom.setAtiva(false);
                    provedores.put(custom.getIdApi(), custom);
                }
            }
            LoggerPorto.api(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Provedores legados migrados para as 3 APIs gratuitas reais",
                    "Substituídas URLs fictícias anteriores (CEPEA/B3) por Yahoo Finance, AwesomeAPI e BCB PTAX/SGS · Total: "
                            + provedores.size() + " provedor(es)"
            );
            return;
        }

        provedores.clear();
        cacheCotacoes.clear();
        idApiAtiva = null;
        idApiDoCache = null;
        for (ProvedorApi p : listaProvedores) {
            if (p != null && p.getIdApi() != null) {
                provedores.put(p.getIdApi(), p);
                if (p.isAtiva()) {
                    idApiAtiva = p.getIdApi();
                }
            }
        }
        if (idApiAtiva == null && !provedores.isEmpty()) {
            ativarApiInterno(provedores.keySet().iterator().next(), false);
        } else {
            idApiDoCache = idApiAtiva;
        }
        ProvedorApi ativa = getApiAtiva();
        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "Provedores de API restaurados da planilha",
                provedores.size() + " provedor(es) · Ativa: " + (ativa != null ? ativa.getNome() : "nenhuma")
        );
    }

    private static boolean ehProvedorGratuitoReal(ProvedorApi p) {
        if (p == null || p.getUrlEndpoint() == null) {
            return false;
        }
        String url = p.getUrlEndpoint().toLowerCase(java.util.Locale.ROOT);
        return url.contains("finance.yahoo.com")
                || url.contains("awesomeapi.com.br")
                || url.contains("api.bcb.gov.br")
                || url.contains("open.er-api.com");
    }

    private static boolean ehProvedorLegadoFicticio(ProvedorApi p) {
        if (p == null || p.getUrlEndpoint() == null) {
            return false;
        }
        String url = p.getUrlEndpoint().toLowerCase(java.util.Locale.ROOT);
        return url.contains("cepea.esalq.usp.br")
                || url.contains("interno.pscporto.com.br")
                || (url.contains("commodities-api.com") && url.contains("demo"));
    }

    /**
     * Exporta o cache atual de cotacoes (para persistencia na aba Cotacoes_Cache da planilha .xlsx).
     */
    public List<CotacaoMaterial> exportarCacheCotacoes() {
        return new ArrayList<>(cacheCotacoes.values());
    }

    /**
     * Restaura cotacoes cacheadas da planilha .xlsx para evitar chamadas HTTP desnecessarias dentro do TTL.
     */
    public void restaurarCacheCotacoes(List<CotacaoMaterial> cotacoesSalvas) {
        cacheCotacoes.clear();
        idApiDoCache = idApiAtiva;
        if (cotacoesSalvas == null || cotacoesSalvas.isEmpty()) {
            return;
        }
        for (CotacaoMaterial cot : cotacoesSalvas) {
            if (cot != null && cot.getCodigoCommodity() != null && !cot.getCodigoCommodity().isBlank()) {
                String chave = Carga.normalizarCodigoCommodity(cot.getCodigoCommodity());
                cacheCotacoes.put(chave, cot);
            }
        }
        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "Cache de cotações restaurado da planilha",
                cacheCotacoes.size() + " material(is) restaurado(s): " + String.join(", ", cacheCotacoes.keySet())
        );
    }

    public String getStatusCurtoTopbar() {
        ProvedorApi ativa = getApiAtiva();
        return ativa != null ? ativa.getStatusCurtoTopbar() : "API Desconectada";
    }

    public String getStatusCompletoDashboard() {
        ProvedorApi ativa = getApiAtiva();
        return ativa != null ? ativa.getStatusCompletoDashboard() : "API Desconectada";
    }

    /**
     * Consulta UM UNICO material sob demanda (ex.: "Arroz beneficiado" -> busca somente ARROZ / ZR=F).
     * Se ja existir no cache dentro do TTL da API ativa e forcarAtualizacao=false, retorna do cache (0 HTTP).
     */
    public CotacaoMaterial consultarMaterialSobDemanda(String descricaoOuCodigo, boolean forcarAtualizacao) {
        if (descricaoOuCodigo == null || descricaoOuCodigo.isBlank()) {
            return null;
        }
        String codigo = Carga.normalizarCodigoCommodity(descricaoOuCodigo);
        String nomeAmigavel = nomeAmigavelMaterial(codigo, descricaoOuCodigo);
        ProvedorApi ativa = getApiAtiva();

        if (ativa == null) {
            if (!CatalogoCommoditiesGratuitas.possuiCommodityReconhecida(codigo)) {
                LoggerPorto.alerta(
                        CategoriaLog.API_COTACAO,
                        "GerenciadorApisCotacao",
                        "Material sem cotação automática na API",
                        codigo + " (" + nomeAmigavel + ") está fora do catálogo oficial — preço retornado: R$ 0,00/t"
                );
                return new CotacaoMaterial(codigo, nomeAmigavel, 0.0, FONTE_SEM_COTACAO,
                        java.time.LocalDateTime.now(), false, "", true);
            }
            return new CotacaoMaterial(codigo, nomeAmigavel,
                    ClienteHttpCotacao.precoReferenciaPadrao(codigo), "Referência Local");
        }

        if (!ativa.getIdApi().equals(idApiDoCache)) {
            cacheCotacoes.clear();
            idApiDoCache = ativa.getIdApi();
        }

        CotacaoMaterial emCache = cacheCotacoes.get(codigo);
        if (!forcarAtualizacao && emCache != null && !emCache.estaExpirada(ativa.getIntervaloMinutos())) {
            ultimasConsultasHttp = 0;
            ultimosAcertosCache = 1;
            LoggerPorto.info(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Cotação individual servida do cache (0 HTTP)",
                    codigo + " (" + emCache.getNomeExibicao() + ") · TTL " + ativa.getIntervaloMinutos() + " min válido"
            );
            return emCache;
        }

        ClienteHttpCotacao.ResultadoCotacaoIndividual res =
                clienteHttp.buscarPrecoIndividualSobDemanda(ativa, codigo, true);
        boolean semCotacao = res.isSemCotacaoAutomatica()
                || (res.getPrecoPorToneladaBrl() <= 0 && !CatalogoCommoditiesGratuitas.possuiCommodityReconhecida(codigo));

        CotacaoMaterial nova;
        if (semCotacao) {
            nova = new CotacaoMaterial(
                    codigo,
                    nomeAmigavel,
                    0.0,
                    FONTE_SEM_COTACAO,
                    java.time.LocalDateTime.now(),
                    false,
                    res.getTickerUtilizado(),
                    true
            );
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Material fora do catálogo — sem cotação automática na API",
                    codigo + " (" + nomeAmigavel + ") · Preço definido em R$ 0,00/t (defina preço manual se necessário)"
            );
        } else {
            double preco = res.getPrecoPorToneladaBrl() > 0
                    ? res.getPrecoPorToneladaBrl()
                    : ClienteHttpCotacao.precoReferenciaPadrao(codigo);
            nova = new CotacaoMaterial(
                    codigo,
                    nomeAmigavel,
                    preco,
                    res.getOrigemDetalhada(),
                    java.time.LocalDateTime.now(),
                    res.isOnline(),
                    res.getTickerUtilizado(),
                    false
            );
            LoggerPorto.api(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Cotação individual consultada sob demanda",
                    String.format("%s (%s) · Preço: R$ %.2f/t · Origem: %s · Requisições HTTP: %d · Latência: %d ms",
                            codigo,
                            nova.getTickerUtilizado().isBlank() ? "DIRETO" : nova.getTickerUtilizado(),
                            nova.getPrecoPorToneladaBrl(),
                            nova.getFonteApi(),
                            res.getRequisicoesHttpFeitas(),
                            res.getLatenciaMs()),
                    res.isOnline()
            );
        }
        cacheCotacoes.put(codigo, nova);
        ultimasConsultasHttp = res.getRequisicoesHttpFeitas();
        ultimosAcertosCache = 0;
        return nova;
    }

    /**
     * Regra oficial: consulta na API SOMENTE os materiais que existem cadastrados
     * no patio de espera ou nos poroes dos navios atracados, respeitando o TTL do cache!
     */
    public List<CotacaoMaterial> sincronizarApenasCargasCadastradas(GestorPatio gestor) {
        return sincronizarApenasCargasCadastradas(gestor, true, false);
    }

    public List<CotacaoMaterial> sincronizarApenasCargasCadastradas(GestorPatio gestor, boolean permitirFallbackLocal) {
        return sincronizarApenasCargasCadastradas(gestor, permitirFallbackLocal, false);
    }

    public List<CotacaoMaterial> sincronizarApenasCargasCadastradas(GestorPatio gestor,
                                                                    boolean permitirFallbackLocal,
                                                                    boolean forcarAtualizacao) {
        ProvedorApi ativa = getApiAtiva();
        if (gestor == null || ativa == null) {
            cacheCotacoes.clear();
            ultimasConsultasHttp = 0;
            ultimosAcertosCache = 0;
            return new ArrayList<>();
        }

        if (!ativa.getIdApi().equals(idApiDoCache)) {
            cacheCotacoes.clear();
            idApiDoCache = ativa.getIdApi();
        }

        // 1. Descobre EXATAMENTE quais commodities estao cadastradas hoje no patio + navios
        Map<String, String> codigosENomes = new LinkedHashMap<>();
        for (Carga carga : gestor.listarTodasCargasDoTerminal()) {
            codigosENomes.putIfAbsent(
                    carga.getCodigoCommodity(),
                    nomeAmigavelMaterial(carga.getCodigoCommodity(), carga.getDescricaoCarga())
            );
        }

        if (codigosENomes.isEmpty()) {
            cacheCotacoes.clear();
            ultimasConsultasHttp = 0;
            ultimosAcertosCache = 0;
            LoggerPorto.info(
                    CategoriaLog.API_COTACAO,
                    "GerenciadorApisCotacao",
                    "Sincronização de cotações sem materiais (0 HTTP)",
                    "Nenhuma carga cadastrada no pátio ou nos navios para cotação"
            );
            return new ArrayList<>();
        }

        // 2. Remove do cache materiais que foram despachados e nao existem mais no terminal
        Iterator<String> it = cacheCotacoes.keySet().iterator();
        while (it.hasNext()) {
            if (!codigosENomes.containsKey(it.next())) {
                it.remove();
            }
        }

        // 3. Consulta SOB DEMANDA apenas os materiais faltantes ou com TTL expirado!
        int ttlMinutos = ativa.getIntervaloMinutos();
        int acertosCache = 0;
        int consultadosAgora = 0;
        int requisicoesHttpNestaSinc = 0;
        boolean houveOnline = false;
        Set<String> materiaisConsultados = new LinkedHashSet<>();
        Set<String> materiaisDoCache = new LinkedHashSet<>();

        for (Map.Entry<String, String> entry : codigosENomes.entrySet()) {
            String codigo = entry.getKey();
            String nome = entry.getValue();
            CotacaoMaterial emCache = cacheCotacoes.get(codigo);

            if (!forcarAtualizacao && emCache != null && !emCache.estaExpirada(ttlMinutos)) {
                acertosCache++;
                materiaisDoCache.add(codigo);
                if (emCache.isOrigemOnline()) {
                    houveOnline = true;
                }
                continue;
            }

            ClienteHttpCotacao.ResultadoCotacaoIndividual res =
                    clienteHttp.buscarPrecoIndividualSobDemanda(ativa, codigo, permitirFallbackLocal);
            requisicoesHttpNestaSinc += res.getRequisicoesHttpFeitas();
            consultadosAgora++;
            materiaisConsultados.add(codigo + (res.getTickerUtilizado().isBlank() ? "" : "(" + res.getTickerUtilizado() + ")"));
            if (res.isOnline()) {
                houveOnline = true;
            }

            boolean semCotacao = res.isSemCotacaoAutomatica()
                    || (res.getPrecoPorToneladaBrl() <= 0 && !CatalogoCommoditiesGratuitas.possuiCommodityReconhecida(codigo));

            if (semCotacao) {
                cacheCotacoes.put(codigo, new CotacaoMaterial(
                        codigo,
                        nome,
                        0.0,
                        FONTE_SEM_COTACAO,
                        java.time.LocalDateTime.now(),
                        false,
                        res.getTickerUtilizado(),
                        true
                ));
                LoggerPorto.alerta(
                        CategoriaLog.API_COTACAO,
                        "GerenciadorApisCotacao",
                        "Material sem cotação automática na sincronização",
                        codigo + " (" + nome + ") fora do catálogo oficial — mantido em R$ 0,00/t"
                );
            } else {
                double precoTonelada = res.getPrecoPorToneladaBrl() > 0
                        ? res.getPrecoPorToneladaBrl()
                        : ClienteHttpCotacao.precoReferenciaPadrao(codigo);

                cacheCotacoes.put(codigo, new CotacaoMaterial(
                        codigo,
                        nome,
                        precoTonelada,
                        res.getOrigemDetalhada(),
                        java.time.LocalDateTime.now(),
                        res.isOnline(),
                        res.getTickerUtilizado(),
                        false
                ));
            }
        }

        ultimasConsultasHttp = requisicoesHttpNestaSinc;
        ultimosAcertosCache = acertosCache;

        String resumoOrigem = consultadosAgora == 0
                ? "100% Cache TTL (" + ttlMinutos + " min)"
                : (houveOnline ? "Online sob demanda" : "Fallback referência local");

        LoggerPorto.api(
                CategoriaLog.API_COTACAO,
                "GerenciadorApisCotacao",
                "Sincronização sob demanda concluída (somente materiais cadastrados)",
                String.format("API: %s · Total cadastrados: %d · Consultados agora: %d [%s] · Reutilizados do cache: %d [%s] · Requisições HTTP: %d · Origem: %s",
                        ativa.getNome(),
                        codigosENomes.size(),
                        consultadosAgora,
                        materiaisConsultados.isEmpty() ? "nenhum" : String.join(", ", materiaisConsultados),
                        acertosCache,
                        materiaisDoCache.isEmpty() ? "nenhum" : String.join(", ", materiaisDoCache),
                        requisicoesHttpNestaSinc,
                        resumoOrigem)
        );

        // Retorna na mesma ordem dos materiais cadastrados
        List<CotacaoMaterial> resultado = new ArrayList<>();
        for (String codigo : codigosENomes.keySet()) {
            CotacaoMaterial cot = cacheCotacoes.get(codigo);
            if (cot != null) {
                resultado.add(cot);
            }
        }
        return resultado;
    }

    public CotacaoMaterial obterCotacao(String codigoCommodity) {
        if (codigoCommodity == null) {
            return null;
        }
        String chave = Carga.normalizarCodigoCommodity(codigoCommodity);
        CotacaoMaterial existente = cacheCotacoes.get(chave);
        if (existente != null) {
            return existente;
        }
        if (!CatalogoCommoditiesGratuitas.possuiCommodityReconhecida(chave)) {
            return new CotacaoMaterial(
                    chave,
                    nomeAmigavelMaterial(chave, chave),
                    0.0,
                    FONTE_SEM_COTACAO,
                    java.time.LocalDateTime.now(),
                    false,
                    "",
                    true
            );
        }
        ProvedorApi ativa = getApiAtiva();
        String fonte = ativa != null ? ativa.getNome() : "Referência Local";
        return new CotacaoMaterial(chave, nomeAmigavelMaterial(chave, chave),
                ClienteHttpCotacao.precoReferenciaPadrao(chave), fonte);
    }

    public List<CotacaoMaterial> listarCotacoesCadastradas(GestorPatio gestor) {
        if (gestor != null) {
            // Verifica se ha novos materiais cadastrados ou cache vazio — puxa sob demanda somente o necessario!
            return sincronizarApenasCargasCadastradas(gestor);
        }
        return new ArrayList<>(cacheCotacoes.values());
    }

    public double calcularValorCarga(Carga carga) {
        if (carga == null) {
            return 0.0;
        }
        if (carga.getPrecoManualTonelada() != null && carga.getPrecoManualTonelada() > 0) {
            return carga.getPesoCarga() * carga.getPrecoManualTonelada();
        }
        CotacaoMaterial cotacao = obterCotacao(carga.getCodigoCommodity());
        if (cotacao == null || cotacao.isSemCotacaoAutomatica()) {
            return 0.0;
        }
        return cotacao.calcularValor(carga.getPesoCarga());
    }

    public double estimarValorNovaCarga(String descricaoMaterial, double pesoToneladas) {
        if (descricaoMaterial == null || descricaoMaterial.isBlank() || pesoToneladas <= 0) {
            return 0;
        }
        String codigo = Carga.normalizarCodigoCommodity(descricaoMaterial);
        return obterCotacao(codigo).calcularValor(pesoToneladas);
    }

    public double calcularValorNavio(Navio navio) {
        if (navio == null) {
            return 0;
        }
        double total = 0;
        for (Carga carga : navio.getCargasNavio()) {
            total += calcularValorCarga(carga);
        }
        return total;
    }

    public double calcularValorEmbarcadoTotal(GestorPatio gestor) {
        if (gestor == null) {
            return 0;
        }
        double total = 0;
        for (Navio navio : gestor.listarNaviosPorto()) {
            total += calcularValorNavio(navio);
        }
        return total;
    }

    public double calcularValorPatio(GestorPatio gestor) {
        if (gestor == null) {
            return 0;
        }
        double total = 0;
        for (Carga carga : gestor.listarCargasPatio()) {
            total += calcularValorCarga(carga);
        }
        return total;
    }

    public double calcularValorTotalTerminal(GestorPatio gestor) {
        return calcularValorEmbarcadoTotal(gestor) + calcularValorPatio(gestor);
    }

    public static String nomeAmigavelMaterial(String codigoCommodity, String fallbackDescricao) {
        return CatalogoCommoditiesGratuitas.nomeAmigavel(codigoCommodity, fallbackDescricao);
    }
}
