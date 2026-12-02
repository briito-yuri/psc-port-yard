package Api;

import Logs.CategoriaLog;
import Logs.LoggerPorto;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cliente HTTP 100% Java puro (java.net.http.HttpClient) para cotacoes de commodities SOB DEMANDA.
 * <p>
 * Recursos principais:
 * - Consulta individual por commodity cadastrada (ex.: se o terminal so tem ARROZ, dispara 1 unica
 * requisicao leve para ZR=F no Yahoo Finance v8 em vez de baixar todas as commodities do mundo).
 * - Cambio USD -> BRL ao vivo (gratuito, sem chave) com cache em memoria (TTL 15 min):
 * 1) AwesomeAPI (economia.awesomeapi.com.br/json/last/USD-BRL)
 * 2) Open ER-API (open.er-api.com/v6/latest/USD)
 * 3) Banco Central do Brasil SGS Serie 1 (api.bcb.gov.br/dados/serie/bcdata.sgs.1/dados/ultimos/1?formato=json)
 * - Suporte a endpoints REST customizados com placeholders ({symbol}, {commodity}, {material}) ou query param.
 * - Fallback local transparente caso o ambiente esteja sem acesso a internet.
 */
public class ClienteHttpCotacao {

    public static final String URL_AWESOME_USD_BRL = "https://economia.awesomeapi.com.br/json/last/USD-BRL";
    public static final String URL_OPEN_ER_USD = "https://open.er-api.com/v6/latest/USD";
    public static final String URL_BCB_SGS_USD = "https://api.bcb.gov.br/dados/serie/bcdata.sgs.1/dados/ultimos/1?formato=json";
    public static final String URL_YAHOO_TEMPLATE = "https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?interval=1d&range=5d";
    public static final String FONTE_SEM_COTACAO = "Sem cotação automática (API)";

    private static final String USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) PSC-Porto/1.0";
    private static final Duration TIMEOUT_HTTP = Duration.ofSeconds(4);
    private static final Duration TIMEOUT_CAMBIO = Duration.ofSeconds(3);
    private static final Duration TTL_CAMBIO_USD_BRL = Duration.ofMinutes(15);

    private static final Pattern PAR_JSON_NUMERICO = Pattern.compile("\"([A-Za-z0-9_\\- ]+)\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern PAR_JSON_STRING_NUMERICA = Pattern.compile("\"([A-Za-z0-9_\\- ]+)\"\\s*:\\s*\"([0-9]+(?:[.,][0-9]+)?)\"");
    private static final Pattern YAHOO_REGULAR_PRICE = Pattern.compile("\"regularMarketPrice\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern YAHOO_PREV_CLOSE = Pattern.compile("\"chartPreviousClose\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern YAHOO_CURRENCY = Pattern.compile("\"currency\"\\s*:\\s*\"([A-Za-z]+)\"");
    private static final Pattern AWESOME_BID = Pattern.compile("\"bid\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]+)?)\"?");
    private static final Pattern AWESOME_ASK = Pattern.compile("\"ask\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]+)?)\"?");
    private static final Pattern OPEN_ER_BRL = Pattern.compile("\"BRL\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern BCB_VALOR = Pattern.compile("\"valor\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]+)?)\"?");

    public static final class ResultadoCotacaoIndividual {
        private final String codigoCommodity;
        private final double precoPorToneladaBrl;
        private final boolean online;
        private final String origemDetalhada;
        private final String tickerUtilizado;
        private final long latenciaMs;
        private final int requisicoesHttpFeitas;
        private final boolean semCotacaoAutomatica;

        public ResultadoCotacaoIndividual(String codigoCommodity, double precoPorToneladaBrl, boolean online, String origemDetalhada, String tickerUtilizado, long latenciaMs, int requisicoesHttpFeitas) {
            this(codigoCommodity, precoPorToneladaBrl, online, origemDetalhada, tickerUtilizado, latenciaMs, requisicoesHttpFeitas, false);
        }

        public ResultadoCotacaoIndividual(String codigoCommodity, double precoPorToneladaBrl, boolean online, String origemDetalhada, String tickerUtilizado, long latenciaMs, int requisicoesHttpFeitas, boolean semCotacaoAutomatica) {
            this.codigoCommodity = codigoCommodity;
            this.precoPorToneladaBrl = semCotacaoAutomatica ? 0.0 : Math.max(0, precoPorToneladaBrl);
            this.online = !semCotacaoAutomatica && online;
            this.origemDetalhada = origemDetalhada;
            this.tickerUtilizado = tickerUtilizado == null ? "" : tickerUtilizado;
            this.latenciaMs = Math.max(0, latenciaMs);
            this.requisicoesHttpFeitas = Math.max(0, requisicoesHttpFeitas);
            this.semCotacaoAutomatica = semCotacaoAutomatica;
        }

        public String getCodigoCommodity() {
            return codigoCommodity;
        }

        public double getPrecoPorToneladaBrl() {
            return precoPorToneladaBrl;
        }

        public boolean isOnline() {
            return online;
        }

        public String getOrigemDetalhada() {
            return origemDetalhada;
        }

        public String getTickerUtilizado() {
            return tickerUtilizado;
        }

        public long getLatenciaMs() {
            return latenciaMs;
        }

        public int getRequisicoesHttpFeitas() {
            return requisicoesHttpFeitas;
        }

        public boolean isSemCotacaoAutomatica() {
            return semCotacaoAutomatica;
        }
    }

    private final HttpClient httpClient;
    private final AtomicLong totalRequisicoesHttp = new AtomicLong(0);
    private final java.util.List<String> historicoUrlsConsultadas = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    private volatile boolean ultimaConsultaOnline = false;
    private volatile double taxaUsdBrlCache = CatalogoCommoditiesGratuitas.TAXA_USD_BRL_FALLBACK;
    private volatile boolean cambioCacheOnline = false;
    private volatile String fonteCambioCache = "Referência Offline (USD/BRL 5,75)";
    private volatile Instant cambioAtualizadoEm = null;
    private final Object lockCambio = new Object();

    public ClienteHttpCotacao() {
        this.httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT_HTTP).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    public boolean ultimoUsoFoiOnline() {
        return ultimaConsultaOnline;
    }

    public long getTotalRequisicoesHttp() {
        return totalRequisicoesHttp.get();
    }

    public java.util.List<String> getHistoricoUrlsConsultadas() {
        synchronized (historicoUrlsConsultadas) {
            return new java.util.ArrayList<>(historicoUrlsConsultadas);
        }
    }

    public void limparHistoricoUrlsConsultadas() {
        historicoUrlsConsultadas.clear();
    }

    public double getTaxaUsdBrlAtual() {
        return taxaUsdBrlCache;
    }

    public boolean isCambioOnline() {
        return cambioCacheOnline;
    }

    public String getFonteUltimoCambioUsdBrl() {
        return fonteCambioCache;
    }

    // ==================== TESTE DE CONEXAO HTTP ====================

    /**
     * Testa conectividade HTTP real (GET) no endpoint configurado e mede latencia em ms.
     * Se a URL possuir template ({symbol}, {commodity}, {material}), substitui por Arroz (ZR=F / ARROZ)
     * para executar um teste real e leve de 1 unica commodity.
     */
    public boolean testarConexao(ProvedorApi provedor) {
        if (provedor == null || provedor.getUrlEndpoint() == null || provedor.getUrlEndpoint().isBlank()) {
            LoggerPorto.alerta(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Teste de conexão HTTP abortado", "Provedor nulo ou URL do endpoint não informada");
            return false;
        }
        String urlTeste = resolverUrlParaTeste(provedor.getUrlEndpoint());
        long inicio = System.currentTimeMillis();
        try {
            HttpResponse<String> resp = executarGet(urlTeste, provedor.getTokenBearer());
            long latencia = System.currentTimeMillis() - inicio;
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            provedor.registrarStatusConexao(ok, latencia);
            if (ok) {
                atualizarCambioSeRespostaForCambio(urlTeste, resp.body());
                LoggerPorto.api(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Teste de conexão HTTP aprovado", provedor.getNome() + " · URL: " + urlTeste + " · HTTP " + resp.statusCode() + " · Latência: " + latencia + " ms", true);
            } else {
                LoggerPorto.alerta(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Teste de conexão HTTP retornou erro", provedor.getNome() + " · URL: " + urlTeste + " · HTTP " + resp.statusCode() + " · Latência: " + latencia + " ms");
            }
            return ok;
        } catch (Exception e) {
            long latencia = System.currentTimeMillis() - inicio;
            provedor.registrarStatusConexao(false, latencia);
            LoggerPorto.alerta(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Teste de conexão HTTP falhou", provedor.getNome() + " · URL: " + urlTeste + " · Motivo: " + e.getClass().getSimpleName() + (e.getMessage() != null ? " (" + e.getMessage() + ")" : "") + " · Latência: " + latencia + " ms");
            return false;
        }
    }

    // ==================== CAMBIO USD -> BRL AO VIVO (COM CACHE 15 MIN) ====================

    /**
     * Obtem a cotacao USD -> BRL ao vivo de APIs publicas gratuitas sem chave, com cache de 15 minutos:
     * AwesomeAPI -> Open ER-API -> Banco Central SGS (Serie 1) -> Fallback local 5,75.
     */
    public double obterTaxaUsdBrl(boolean forcarAtualizacao) {
        synchronized (lockCambio) {
            if (!forcarAtualizacao && cambioAtualizadoEm != null) {
                Duration idade = Duration.between(cambioAtualizadoEm, Instant.now());
                if (idade.compareTo(TTL_CAMBIO_USD_BRL) < 0) {
                    return taxaUsdBrlCache;
                }
            }

            // 1. AwesomeAPI Economia Brasil (tempo real, gratis, sem chave)
            Double awesome = consultarCambioAwesomeApi(URL_AWESOME_USD_BRL);
            if (awesome != null) {
                atualizarCacheCambio(awesome, true, "AwesomeAPI USD/BRL");
                return awesome;
            }

            // 2. Open ER-API (global, gratis, sem chave)
            Double openEr = consultarCambioOpenErApi(URL_OPEN_ER_USD);
            if (openEr != null) {
                atualizarCacheCambio(openEr, true, "Open ER-API USD/BRL");
                return openEr;
            }

            // 3. Banco Central do Brasil SGS Serie 1 (oficial Gov.br, gratis, sem chave)
            Double bcb = consultarCambioBcbSgs(URL_BCB_SGS_USD);
            if (bcb != null) {
                atualizarCacheCambio(bcb, true, "BCB SGS/PTAX USD/BRL");
                return bcb;
            }

            // 4. Offline: mantem taxa de referencia segura
            atualizarCacheCambio(CatalogoCommoditiesGratuitas.TAXA_USD_BRL_FALLBACK, false, "Referência Offline (USD/BRL 5,75)");
            return taxaUsdBrlCache;
        }
    }

    private void atualizarCacheCambio(double taxa, boolean online, String fonte) {
        this.taxaUsdBrlCache = taxa;
        this.cambioCacheOnline = online;
        this.fonteCambioCache = fonte;
        this.cambioAtualizadoEm = Instant.now();
    }

    private Double consultarCambioAwesomeApi(String url) {
        try {
            HttpResponse<String> resp = executarGet(url, "", TIMEOUT_CAMBIO);
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return extrairTaxaAwesomeApi(resp.body());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Double consultarCambioOpenErApi(String url) {
        try {
            HttpResponse<String> resp = executarGet(url, "", TIMEOUT_CAMBIO);
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return extrairTaxaOpenErApi(resp.body());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Double consultarCambioBcbSgs(String url) {
        try {
            HttpResponse<String> resp = executarGet(url, "", TIMEOUT_CAMBIO);
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return extrairTaxaBcbSgs(resp.body());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void atualizarCambioSeRespostaForCambio(String url, String body) {
        if (url == null || body == null || body.isBlank()) {
            return;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        synchronized (lockCambio) {
            if (lower.contains("awesomeapi.com.br")) {
                Double taxa = extrairTaxaAwesomeApi(body);
                if (taxa != null) atualizarCacheCambio(taxa, true, "AwesomeAPI USD/BRL");
            } else if (lower.contains("open.er-api.com")) {
                Double taxa = extrairTaxaOpenErApi(body);
                if (taxa != null) atualizarCacheCambio(taxa, true, "Open ER-API USD/BRL");
            } else if (lower.contains("api.bcb.gov.br")) {
                Double taxa = extrairTaxaBcbSgs(body);
                if (taxa != null) atualizarCacheCambio(taxa, true, "BCB SGS/PTAX USD/BRL");
            }
        }
    }

    // ==================== CONSULTA INDIVIDUAL SOB DEMANDA ====================

    /**
     * Consulta o preco em R$/tonelada de UM UNICO material sob demanda na API informada.
     * Ideal para manter a aplicacao leve: se o terminal so tiver ARROZ, busca somente ARROZ (ZR=F).
     */
    public ResultadoCotacaoIndividual buscarPrecoIndividualSobDemanda(ProvedorApi provedor, String codigoCommodity) {
        return buscarPrecoIndividualSobDemanda(provedor, codigoCommodity, true);
    }

    public ResultadoCotacaoIndividual buscarPrecoIndividualSobDemanda(ProvedorApi provedor, String codigoCommodity, boolean permitirFallbackLocal) {
        String codigo = Objects.Carga.normalizarCodigoCommodity(codigoCommodity);
        CatalogoCommoditiesGratuitas.DefinicaoCommodity def = CatalogoCommoditiesGratuitas.buscarDefinicao(codigo);
        long inicio = System.currentTimeMillis();
        long reqAntes = totalRequisicoesHttp.get();

        if (provedor == null || provedor.getUrlEndpoint() == null || provedor.getUrlEndpoint().isBlank()) {
            ultimaConsultaOnline = false;
            if (def == null) {
                LoggerPorto.alerta(
                        CategoriaLog.API_COTACAO,
                        "ClienteHttpCotacao",
                        "Material fora do catálogo (sem cotação automática)",
                        "Código: " + codigo + " · Nenhuma API configurada e fora do catálogo oficial — retornando R$ 0,00/t"
                );
                return new ResultadoCotacaoIndividual(codigo, 0.0, false, FONTE_SEM_COTACAO, "", 0, 0, true);
            }
            double fallback = def.getPrecoReferenciaBrlPorTonelada();
            return new ResultadoCotacaoIndividual(codigo, fallback, false, "Referência Local (sem API configurada)", "", 0, 0);
        }

        String url = provedor.getUrlEndpoint().trim();
        String urlLower = url.toLowerCase(Locale.ROOT);

        // 1. Yahoo Finance v8 Chart API (1 requisicao individual por commodity usando seu ticker exato!)
        if (ehEndpointYahooFinance(urlLower)) {
            return consultarYahooIndividual(provedor, codigo, def, permitirFallbackLocal, inicio, reqAntes);
        }

        // 2. Provedor baseado em Cambio AwesomeAPI / Open ER-API (1 unica chamada leve de cambio em cache)
        if (urlLower.contains("awesomeapi.com.br") || urlLower.contains("open.er-api.com")) {
            return consultarViaProvedorCambio(provedor, codigo, def, permitirFallbackLocal, inicio, reqAntes, false);
        }

        // 3. Provedor oficial Banco Central do Brasil (BCB SGS / PTAX)
        if (urlLower.contains("api.bcb.gov.br")) {
            return consultarViaProvedorCambio(provedor, codigo, def, permitirFallbackLocal, inicio, reqAntes, true);
        }

        // 4. Endpoint REST generico cadastrado pelo usuario (passa somente esta commodity!)
        return consultarRestGenericoIndividual(provedor, codigo, def, permitirFallbackLocal, inicio, reqAntes);
    }

    private ResultadoCotacaoIndividual consultarYahooIndividual(ProvedorApi provedor, String codigo, CatalogoCommoditiesGratuitas.DefinicaoCommodity def, boolean permitirFallbackLocal, long inicio, long reqAntes) {
        // Material fora do catalogo oficial de commodities: NUNCA inventa preco generico!
        if (def == null) {
            long latencia = Math.max(0, System.currentTimeMillis() - inicio);
            int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
            ultimaConsultaOnline = false;
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "ClienteHttpCotacao",
                    "Material fora do catálogo de commodities (sem cotação automática)",
                    "Código: " + codigo + " · Provedor: " + provedor.getNome()
                            + " · Retornando R$ 0,00/t (configure preço manual na carga se desejar)"
            );
            return new ResultadoCotacaoIndividual(codigo, 0.0, false, FONTE_SEM_COTACAO, "", latencia, reqs, true);
        }

        // Caso a commodity reconhecida nao tenha ticker direto em bolsa (ex.: FERTILIZANTE),
        // evita chamada inutil ao Yahoo e aplica cambio USD/BRL ao vivo se disponivel.
        if (!def.possuiTickerYahoo()) {
            double taxaUsd = obterTaxaUsdBrl(false);
            long latencia = Math.max(1, System.currentTimeMillis() - inicio);
            int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
            double precoBrl = def.calcularViaCambioUsdBrl(taxaUsd);

            if (cambioCacheOnline) {
                ultimaConsultaOnline = true;
                provedor.registrarStatusConexao(true, latencia);
                String origem = String.format(Locale.forLanguageTag("pt-BR"), "Índice USD × %s (R$ %.2f)", fonteCambioCache, taxaUsd);
                return new ResultadoCotacaoIndividual(codigo, precoBrl, true, origem, "USD-INDEX", latencia, reqs);
            }
            ultimaConsultaOnline = false;
            provedor.registrarStatusConexao(permitirFallbackLocal, latencia);
            double fallback = def.getPrecoReferenciaBrlPorTonelada();
            return new ResultadoCotacaoIndividual(codigo, fallback, false, "Cache / Referência Local", "", latencia, reqs);
        }

        String ticker = def.getTickerYahoo();
        String urlMaterial = montarUrlYahoo(provedor.getUrlEndpoint(), ticker);

        try {
            HttpResponse<String> resp = executarGet(urlMaterial, provedor.getTokenBearer());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                Double precoYahoo = extrairPrecoYahoo(resp.body());
                if (precoYahoo != null && precoYahoo > 0) {
                    String moeda = extrairMoedaYahoo(resp.body());
                    double taxaUsd = obterTaxaUsdBrl(false);
                    double precoBrlTon = def.converterPrecoYahooParaBrlPorTonelada(precoYahoo, moeda, taxaUsd);
                    long latencia = Math.max(1, System.currentTimeMillis() - inicio);
                    int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);

                    provedor.registrarStatusConexao(true, latencia);
                    ultimaConsultaOnline = true;
                    String origem = String.format("Yahoo Finance (%s) + %s", ticker, fonteCambioCache);
                    LoggerPorto.api(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Cotação individual recebida sob demanda", String.format(Locale.forLanguageTag("pt-BR"), "%s (%s) · Bruto: %.2f %s · USD/BRL: %.2f -> R$ %,.2f/t · %d ms", codigo, ticker, precoYahoo, moeda.isBlank() ? "USD" : moeda, taxaUsd, precoBrlTon, latencia), true);
                    return new ResultadoCotacaoIndividual(codigo, precoBrlTon, true, origem, ticker, latencia, reqs);
                }
            }
        } catch (Exception e) {
            LoggerPorto.alerta(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Yahoo Finance indisponível para " + codigo + " (" + ticker + ")", e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : ""));
        }

        // Fallback inteligente: se o ticker especifico falhou (ex.: TIO=F sem liquidez), tenta dolar ao vivo
        double taxaUsd = obterTaxaUsdBrl(false);
        long latencia = Math.max(1, System.currentTimeMillis() - inicio);
        int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
        if (cambioCacheOnline) {
            double precoIndexado = def.calcularViaCambioUsdBrl(taxaUsd);
            provedor.registrarStatusConexao(true, latencia);
            ultimaConsultaOnline = true;
            String origem = String.format(Locale.forLanguageTag("pt-BR"), "%s (R$ %.2f) + Ref. USD (%s)", fonteCambioCache, taxaUsd, ticker);
            return new ResultadoCotacaoIndividual(codigo, precoIndexado, true, origem, ticker, latencia, reqs);
        }

        ultimaConsultaOnline = false;
        if (permitirFallbackLocal) {
            provedor.registrarStatusConexao(true, Math.max(10, latencia));
            return new ResultadoCotacaoIndividual(codigo, def.getPrecoReferenciaBrlPorTonelada(), false, "Cache / Referência Local", ticker, Math.max(10, latencia), reqs);
        }
        provedor.registrarStatusConexao(false, latencia);
        return new ResultadoCotacaoIndividual(codigo, 0.0, false, "Falha HTTP (offline)", ticker, latencia, reqs);
    }

    private ResultadoCotacaoIndividual consultarViaProvedorCambio(ProvedorApi provedor, String codigo, CatalogoCommoditiesGratuitas.DefinicaoCommodity def, boolean permitirFallbackLocal, long inicio, long reqAntes, boolean preferirBcb) {
        if (def == null) {
            long latencia = Math.max(0, System.currentTimeMillis() - inicio);
            int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
            ultimaConsultaOnline = false;
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "ClienteHttpCotacao",
                    "Material fora do catálogo de commodities (sem cotação automática)",
                    "Código: " + codigo + " · Provedor: " + provedor.getNome()
                            + " · Retornando R$ 0,00/t (sem inventar preço genérico)"
            );
            return new ResultadoCotacaoIndividual(codigo, 0.0, false, FONTE_SEM_COTACAO, "", latencia, reqs, true);
        }

        double taxaUsd;
        synchronized (lockCambio) {
            boolean cacheValido = cambioAtualizadoEm != null && Duration.between(cambioAtualizadoEm, Instant.now()).compareTo(TTL_CAMBIO_USD_BRL) < 0 && cambioCacheOnline && (!preferirBcb || fonteCambioCache.contains("BCB"));
            if (cacheValido) {
                taxaUsd = taxaUsdBrlCache;
            } else {
                Double direta = preferirBcb ? consultarCambioBcbSgs(provedor.getUrlEndpoint()) : (provedor.getUrlEndpoint().toLowerCase(Locale.ROOT).contains("open.er-api.com") ? consultarCambioOpenErApi(provedor.getUrlEndpoint()) : consultarCambioAwesomeApi(provedor.getUrlEndpoint()));
                if (direta != null) {
                    String rotuloFonte = preferirBcb ? "BCB SGS/PTAX USD/BRL" : "AwesomeAPI USD/BRL";
                    atualizarCacheCambio(direta, true, rotuloFonte);
                    taxaUsd = direta;
                } else {
                    taxaUsd = obterTaxaUsdBrl(false);
                }
            }
        }

        long latencia = Math.max(1, System.currentTimeMillis() - inicio);
        int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
        double precoBrl = def.calcularViaCambioUsdBrl(taxaUsd);

        if (cambioCacheOnline) {
            provedor.registrarStatusConexao(true, latencia);
            ultimaConsultaOnline = true;
            String origem = String.format(Locale.forLanguageTag("pt-BR"), "%s (R$ %.2f) + Índice Porto", fonteCambioCache, taxaUsd);
            return new ResultadoCotacaoIndividual(codigo, precoBrl, true, origem, "USD-BRL", latencia, reqs);
        }

        ultimaConsultaOnline = false;
        if (permitirFallbackLocal) {
            provedor.registrarStatusConexao(true, Math.max(10, latencia));
            return new ResultadoCotacaoIndividual(codigo, def.getPrecoReferenciaBrlPorTonelada(), false, "Cache / Referência Local", "USD-BRL", Math.max(10, latencia), reqs);
        }
        provedor.registrarStatusConexao(false, latencia);
        return new ResultadoCotacaoIndividual(codigo, 0.0, false, "Falha HTTP (offline)", "USD-BRL", latencia, reqs);
    }

    private ResultadoCotacaoIndividual consultarRestGenericoIndividual(ProvedorApi provedor, String codigo, CatalogoCommoditiesGratuitas.DefinicaoCommodity def, boolean permitirFallbackLocal, long inicio, long reqAntes) {
        String ticker = (def != null && def.possuiTickerYahoo()) ? def.getTickerYahoo() : codigo;
        String urlConsulta = montarUrlRestSobDemanda(provedor.getUrlEndpoint(), codigo, ticker);
        String motivoOffline = "sem resposta HTTP válida";

        try {
            HttpResponse<String> resp = executarGet(urlConsulta, provedor.getTokenBearer());
            long latencia = Math.max(1, System.currentTimeMillis() - inicio);
            int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);

            if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                Double valor = extrairValorParaCommodity(resp.body(), codigo, provedor.getCampoJsonValor(), provedor.getUnidadePreco());
                if (valor != null && valor > 0) {
                    provedor.registrarStatusConexao(true, latencia);
                    ultimaConsultaOnline = true;
                    return new ResultadoCotacaoIndividual(codigo, Math.round(valor * 100.0) / 100.0, true, provedor.getNome() + " (HTTP " + resp.statusCode() + ")", codigo, latencia, reqs);
                }
                motivoOffline = "HTTP " + resp.statusCode() + " sem preço mapeável para " + codigo;
            } else {
                motivoOffline = "HTTP " + resp.statusCode();
            }
        } catch (Exception e) {
            motivoOffline = e.getClass().getSimpleName() + (e.getMessage() != null && !e.getMessage().isBlank() ? ": " + e.getMessage() : "");
        }

        long latencia = Math.max(10, System.currentTimeMillis() - inicio);
        int reqs = (int) (totalRequisicoesHttp.get() - reqAntes);
        ultimaConsultaOnline = false;
        if (def == null) {
            provedor.registrarStatusConexao(false, latencia);
            LoggerPorto.alerta(
                    CategoriaLog.API_COTACAO,
                    "ClienteHttpCotacao",
                    "Material fora do catálogo sem retorno válido na API",
                    provedor.getNome() + " · Material: " + codigo + " · Motivo: " + motivoOffline
                            + " · Retornando R$ 0,00/t (Sem cotação automática)"
            );
            return new ResultadoCotacaoIndividual(codigo, 0.0, false, FONTE_SEM_COTACAO, codigo, latencia, reqs, true);
        }
        if (permitirFallbackLocal) {
            provedor.registrarStatusConexao(true, latencia);
            LoggerPorto.alerta(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Endpoint HTTP indisponível — fallback contratual aplicado", provedor.getNome() + " · Material: " + codigo + " · Motivo: " + motivoOffline);
            return new ResultadoCotacaoIndividual(codigo, def.getPrecoReferenciaBrlPorTonelada(), false, "Cache / Referência Local", codigo, latencia, reqs);
        }

        provedor.registrarStatusConexao(false, latencia);
        LoggerPorto.erro(CategoriaLog.API_COTACAO, "ClienteHttpCotacao", "Falha na consulta HTTP sob demanda (fallback desativado)", provedor.getNome() + " · Material: " + codigo + " · Motivo: " + motivoOffline);
        return new ResultadoCotacaoIndividual(codigo, 0.0, false, "Erro HTTP (" + motivoOffline + ")", codigo, latencia, reqs);
    }

    // ==================== COMPATIBILIDADE RETROATIVA (LOTE SOB DEMANDA) ====================

    /**
     * Consulta SOMENTE os materiais cadastrados no terminal na API ativa (1 chamada leve por material).
     * Mantem 100% de retrocompatibilidade com a assinatura original.
     */
    public Map<String, Double> buscarPrecosEmToneladas(ProvedorApi provedor, Set<String> codigosMateriaisCadastrados, boolean permitirFallbackLocal) {
        Map<String, Double> precosPorTonelada = new HashMap<>();
        ultimaConsultaOnline = false;
        if (provedor == null || codigosMateriaisCadastrados == null || codigosMateriaisCadastrados.isEmpty()) {
            return precosPorTonelada;
        }

        boolean algumOnline = false;
        for (String codigo : codigosMateriaisCadastrados) {
            if (codigo == null || codigo.isBlank()) {
                continue;
            }
            ResultadoCotacaoIndividual res = buscarPrecoIndividualSobDemanda(provedor, codigo, permitirFallbackLocal);
            if (res.getPrecoPorToneladaBrl() > 0) {
                precosPorTonelada.put(res.getCodigoCommodity(), res.getPrecoPorToneladaBrl());
            }
            if (res.isOnline()) {
                algumOnline = true;
            }
        }
        ultimaConsultaOnline = algumOnline;
        return precosPorTonelada;
    }

    // ==================== PARSERS JSON PUROS E HELPERS HTTP ====================

    private HttpResponse<String> executarGet(String url, String tokenBearer) throws Exception {
        return executarGet(url, tokenBearer, TIMEOUT_HTTP);
    }

    private HttpResponse<String> executarGet(String url, String tokenBearer, Duration timeout) throws Exception {
        totalRequisicoesHttp.incrementAndGet();
        synchronized (historicoUrlsConsultadas) {
            if (historicoUrlsConsultadas.size() >= 100) {
                historicoUrlsConsultadas.remove(0);
            }
            historicoUrlsConsultadas.add(url);
        }
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url)).timeout(timeout == null ? TIMEOUT_HTTP : timeout).GET().header("Accept", "application/json").header("User-Agent", USER_AGENT);
        if (tokenBearer != null && !tokenBearer.isBlank()) {
            String header = tokenBearer.startsWith("Bearer ") ? tokenBearer : "Bearer " + tokenBearer;
            req.header("Authorization", header);
        }
        return httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static boolean ehEndpointYahooFinance(String urlLower) {
        return urlLower.contains("finance.yahoo.com") || urlLower.contains("{symbol}");
    }

    static String montarUrlYahoo(String templateUrl, String ticker) {
        String encoded = URLEncoder.encode(ticker, StandardCharsets.UTF_8);
        if (templateUrl.contains("{symbol}")) {
            return templateUrl.replace("{symbol}", encoded);
        }
        if (templateUrl.contains("{commodity}")) {
            return templateUrl.replace("{commodity}", encoded);
        }
        if (templateUrl.endsWith("/")) {
            return templateUrl + encoded + "?interval=1d&range=5d";
        }
        return URL_YAHOO_TEMPLATE.replace("{symbol}", encoded);
    }

    static String montarUrlRestSobDemanda(String urlBase, String codigoCommodity, String ticker) {
        String codEnc = URLEncoder.encode(codigoCommodity, StandardCharsets.UTF_8);
        String tickEnc = URLEncoder.encode(ticker, StandardCharsets.UTF_8);
        if (urlBase.contains("{commodity}") || urlBase.contains("{material}") || urlBase.contains("{symbol}")) {
            return urlBase.replace("{commodity}", codEnc).replace("{material}", codEnc).replace("{symbol}", tickEnc);
        }
        String separador = urlBase.contains("?") ? "&" : "?";
        return urlBase + separador + "commodities=" + codEnc;
    }

    static String resolverUrlParaTeste(String urlEndpoint) {
        String url = urlEndpoint.trim();
        if (url.contains("{symbol}")) {
            url = url.replace("{symbol}", URLEncoder.encode("ZR=F", StandardCharsets.UTF_8));
        }
        if (url.contains("{commodity}")) {
            url = url.replace("{commodity}", "ARROZ");
        }
        if (url.contains("{material}")) {
            url = url.replace("{material}", "ARROZ");
        }
        return url;
    }

    public static Double extrairPrecoYahoo(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        Matcher m = YAHOO_REGULAR_PRICE.matcher(jsonBody);
        if (m.find()) {
            return parseDoubleSeguro(m.group(1));
        }
        Matcher prev = YAHOO_PREV_CLOSE.matcher(jsonBody);
        if (prev.find()) {
            return parseDoubleSeguro(prev.group(1));
        }
        return null;
    }

    public static String extrairMoedaYahoo(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return "USD";
        }
        Matcher m = YAHOO_CURRENCY.matcher(jsonBody);
        return m.find() ? m.group(1) : "USD";
    }

    public static Double extrairTaxaAwesomeApi(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        Matcher bid = AWESOME_BID.matcher(jsonBody);
        if (bid.find()) {
            Double val = parseDoubleSeguro(bid.group(1));
            if (isCambioValido(val)) return val;
        }
        Matcher ask = AWESOME_ASK.matcher(jsonBody);
        if (ask.find()) {
            Double val = parseDoubleSeguro(ask.group(1));
            if (isCambioValido(val)) return val;
        }
        return null;
    }

    public static Double extrairTaxaOpenErApi(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        Matcher m = OPEN_ER_BRL.matcher(jsonBody);
        if (m.find()) {
            Double val = parseDoubleSeguro(m.group(1));
            if (isCambioValido(val)) return val;
        }
        return null;
    }

    public static Double extrairTaxaBcbSgs(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        Matcher m = BCB_VALOR.matcher(jsonBody);
        if (m.find()) {
            Double val = parseDoubleSeguro(m.group(1));
            if (isCambioValido(val)) return val;
        }
        return null;
    }

    private static boolean isCambioValido(Double val) {
        return val != null && val >= 2.0 && val <= 15.0;
    }

    private static Double extrairValorParaCommodity(String jsonBody, String codigoCommodity, String campoJsonValor, UnidadePreco unidade) {
        UnidadePreco unidadeEfetiva = unidade == null ? UnidadePreco.REAIS_POR_TONELADA : unidade;

        // 1. Tenta mapa por nome da commodity no JSON
        Map<String, Double> mapa = extrairPrecosDoJson(jsonBody, unidadeEfetiva);
        Double direto = mapa.get(codigoCommodity.toUpperCase(Locale.ROOT));
        if (direto != null && direto > 0) {
            return direto;
        }

        // 2. Tenta o campo configurado pelo usuario (ex.: "data.preco_tonelada_brl" -> folha "preco_tonelada_brl")
        if (campoJsonValor != null && !campoJsonValor.isBlank()) {
            String folha = campoJsonValor.trim();
            int ultimoPonto = folha.lastIndexOf('.');
            if (ultimoPonto >= 0 && ultimoPonto + 1 < folha.length()) {
                folha = folha.substring(ultimoPonto + 1);
            }
            Pattern pCampo = Pattern.compile("\"" + Pattern.quote(folha) + "\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]+)?)\"?");
            Matcher m = pCampo.matcher(jsonBody);
            if (m.find()) {
                Double bruto = parseDoubleSeguro(m.group(1));
                if (bruto != null && bruto > 0) {
                    return unidadeEfetiva.converterParaTonelada(bruto);
                }
            }
        }
        return null;
    }

    public static Map<String, Double> extrairPrecosDoJson(String jsonBody, UnidadePreco unidade) {
        Map<String, Double> resultado = new HashMap<>();
        if (jsonBody == null || jsonBody.isBlank()) {
            return resultado;
        }
        UnidadePreco unidadeEfetiva = unidade == null ? UnidadePreco.REAIS_POR_TONELADA : unidade;
        Matcher matcher = PAR_JSON_NUMERICO.matcher(jsonBody);
        while (matcher.find()) {
            String chave = Objects.Carga.normalizarCodigoCommodity(matcher.group(1));
            Double valorBruto = parseDoubleSeguro(matcher.group(2));
            if (valorBruto != null && valorBruto > 0) {
                resultado.put(chave, unidadeEfetiva.converterParaTonelada(valorBruto));
            }
        }
        Matcher matcherStr = PAR_JSON_STRING_NUMERICA.matcher(jsonBody);
        while (matcherStr.find()) {
            String chave = Objects.Carga.normalizarCodigoCommodity(matcherStr.group(1));
            Double valorBruto = parseDoubleSeguro(matcherStr.group(2));
            if (valorBruto != null && valorBruto > 0) {
                resultado.putIfAbsent(chave, unidadeEfetiva.converterParaTonelada(valorBruto));
            }
        }
        return resultado;
    }

    private static Double parseDoubleSeguro(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(valor.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static double precoReferenciaPadrao(String codigoCommodity) {
        return CatalogoCommoditiesGratuitas.precoReferenciaBrl(codigoCommodity);
    }
}
