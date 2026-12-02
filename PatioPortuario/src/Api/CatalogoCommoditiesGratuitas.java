package Api;

import java.text.Normalizer;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Catalogo de commodities suportadas por APIs publicas gratuitas (sem chave de API).
 *
 * Cada item mapeia o codigo normalizado do material para:
 * - Nome amigavel em portugues;
 * - Ticker individual na Yahoo Finance v8 Chart API (ex.: ZR=F para Arroz);
 * - Formula exata de conversao da unidade de bolsa para R$/tonelada metrica usando USD/BRL ao vivo;
 * - Preco base em USD/t (para calculo via cambio ao vivo AwesomeAPI / BCB PTAX) e fallback offline em R$/t.
 */
public final class CatalogoCommoditiesGratuitas {

    public static final double TAXA_USD_BRL_FALLBACK = 5.75;
    public static final double PRECO_GENERICO_BRL_TONELADA = 1500.00;
    public static final double PRECO_GENERICO_USD_TONELADA = 260.00;

    // Fatores de conversao exatos para 1 tonelada metrica (1.000 kg)
    public static final double CWT_POR_TONELADA_METRICA = 22.0462262185;      // 1 cwt = 100 lb = 45.359237 kg
    public static final double LIBRAS_POR_TONELADA_METRICA = 2204.62262185;   // 1 t = 2204.6226 lb
    public static final double BUSHELS_SOJA_TRIGO_POR_TONELADA = 36.7437;     // 1 bushel (60 lb) = 27.2155 kg
    public static final double BUSHELS_MILHO_POR_TONELADA = 39.3680;          // 1 bushel (56 lb) = 25.4012 kg
    public static final double GALOES_DIESEL_POR_TONELADA = 310.78;           // diesel maritimo ~0.85 kg/L
    public static final double BARRIS_PETROLEO_POR_TONELADA = 7.33;           // petroleo bruto medio ~7.33 bbl/t

    public enum UnidadeBolsaYahoo {
        CWT_ARROZ,
        BUSHEL_SOJA_TRIGO,
        BUSHEL_MILHO,
        LIBRA_CENTS,
        LIBRA_CARNE_CENTS,
        LIBRA_USD,
        GALAO_DIESEL_USD,
        TONELADA_METRICA_USD,
        BARRIL_PETROLEO_USD,
        INDEXADO_USD_BRL
    }

    public static final class DefinicaoCommodity {
        private final String codigoCanonic;
        private final String nomeExibicao;
        private final String tickerYahoo;
        private final UnidadeBolsaYahoo unidadeBolsa;
        private final double limiarDeteccaoCents;
        private final double precoReferenciaUsdPorTonelada;
        private final double precoReferenciaBrlPorTonelada;
        private final String descricaoUnidadeBolsa;

        public DefinicaoCommodity(String codigoCanonic,
                                  String nomeExibicao,
                                  String tickerYahoo,
                                  UnidadeBolsaYahoo unidadeBolsa,
                                  double limiarDeteccaoCents,
                                  double precoReferenciaUsdPorTonelada,
                                  double precoReferenciaBrlPorTonelada,
                                  String descricaoUnidadeBolsa) {
            this.codigoCanonic = codigoCanonic;
            this.nomeExibicao = nomeExibicao;
            this.tickerYahoo = tickerYahoo;
            this.unidadeBolsa = unidadeBolsa;
            this.limiarDeteccaoCents = limiarDeteccaoCents;
            this.precoReferenciaUsdPorTonelada = precoReferenciaUsdPorTonelada;
            this.precoReferenciaBrlPorTonelada = precoReferenciaBrlPorTonelada;
            this.descricaoUnidadeBolsa = descricaoUnidadeBolsa;
        }

        public String getCodigoCanonic() {
            return codigoCanonic;
        }

        public String getNomeExibicao() {
            return nomeExibicao;
        }

        public String getTickerYahoo() {
            return tickerYahoo;
        }

        public boolean possuiTickerYahoo() {
            return tickerYahoo != null && !tickerYahoo.isBlank();
        }

        public UnidadeBolsaYahoo getUnidadeBolsa() {
            return unidadeBolsa;
        }

        public double getPrecoReferenciaUsdPorTonelada() {
            return precoReferenciaUsdPorTonelada;
        }

        public double getPrecoReferenciaBrlPorTonelada() {
            return precoReferenciaBrlPorTonelada;
        }

        public String getDescricaoUnidadeBolsa() {
            return descricaoUnidadeBolsa;
        }

        /**
         * Converte o preco bruto retornado pela Yahoo Finance v8 Chart API para R$/tonelada metrica,
         * tratando automaticamente escalas em USX (cents) vs USD (dolares).
         */
        public double converterPrecoYahooParaBrlPorTonelada(double precoBruto, String moedaYahoo, double taxaUsdBrl) {
            if (precoBruto <= 0 || taxaUsdBrl <= 0) {
                return calcularViaCambioUsdBrl(taxaUsdBrl);
            }
            boolean moedaEmCents = moedaYahoo != null && "USX".equalsIgnoreCase(moedaYahoo.trim());
            double usdPorTonelada;

            switch (unidadeBolsa) {
                case CWT_ARROZ -> {
                    // ZR=F: CBOT Rough Rice pode vir em USD/cwt (~13-20) ou USX cents/cwt (~1300-2000)
                    double usdPorCwt = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorCwt * CWT_POR_TONELADA_METRICA;
                }
                case BUSHEL_SOJA_TRIGO -> {
                    // ZS=F / ZW=F: CBOT cents/bushel (~500-1500) ou USD/bushel (~5-15)
                    double usdPorBushel = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorBushel * BUSHELS_SOJA_TRIGO_POR_TONELADA;
                }
                case BUSHEL_MILHO -> {
                    // ZC=F: CBOT cents/bushel (~350-700) ou USD/bushel (~3.5-7.0)
                    double usdPorBushel = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorBushel * BUSHELS_MILHO_POR_TONELADA;
                }
                case LIBRA_CENTS -> {
                    // KC=F (Cafe ~200-400 c/lb), SB=F (Acucar ~15-30 c/lb), CT=F (Algodao ~60-110 c/lb)
                    double usdPorLibra = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorLibra * LIBRAS_POR_TONELADA_METRICA;
                }
                case LIBRA_CARNE_CENTS -> {
                    // LE=F: CME Live Cattle (~175-220 c/lb) convertido para equivalente tonelada exportacao
                    double usdPorLibra = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorLibra * LIBRAS_POR_TONELADA_METRICA;
                }
                case LIBRA_USD -> {
                    // HG=F: COMEX Copper em USD/lb (~3.5-5.5); se vier em cents (~350-550) divide por 100
                    double usdPorLibra = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorLibra * LIBRAS_POR_TONELADA_METRICA;
                }
                case GALAO_DIESEL_USD -> {
                    // HO=F: NYMEX Heating Oil / ULSD em USD/galao (~2.0-3.5)
                    double usdPorGalao = (moedaEmCents || precoBruto > limiarDeteccaoCents)
                            ? (precoBruto / 100.0)
                            : precoBruto;
                    usdPorTonelada = usdPorGalao * GALOES_DIESEL_POR_TONELADA;
                }
                case TONELADA_METRICA_USD -> {
                    // TIO=F: Minerio de Ferro 62% Fe diretamente em USD/tonelada metrica (~85-140)
                    usdPorTonelada = precoBruto;
                }
                case BARRIL_PETROLEO_USD -> {
                    // BZ=F: Brent Crude em USD/barril (~65-100)
                    usdPorTonelada = precoBruto * BARRIS_PETROLEO_POR_TONELADA;
                }
                default -> usdPorTonelada = precoReferenciaUsdPorTonelada;
            }

            double brlPorTonelada = usdPorTonelada * taxaUsdBrl;
            return Math.round(brlPorTonelada * 100.0) / 100.0;
        }

        /**
         * Calcula o preco em R$/t aplicando a taxa USD/BRL ao vivo sobre a referencia internacional em USD/t.
         */
        public double calcularViaCambioUsdBrl(double taxaUsdBrl) {
            double cambio = taxaUsdBrl > 0 ? taxaUsdBrl : TAXA_USD_BRL_FALLBACK;
            double brl = precoReferenciaUsdPorTonelada * cambio;
            return Math.round(brl * 100.0) / 100.0;
        }
    }

    private static final Map<String, DefinicaoCommodity> CATALOGO = new LinkedHashMap<>();

    static {
        registrar(new DefinicaoCommodity(
                "ARROZ", "Arroz beneficiado", "ZR=F",
                UnidadeBolsaYahoo.CWT_ARROZ, 100.0,
                590.00, 3400.00, "CBOT Rough Rice (USD/cwt -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "SOJA", "Soja", "ZS=F",
                UnidadeBolsaYahoo.BUSHEL_SOJA_TRIGO, 100.0,
                375.00, 2150.00, "CBOT Soybeans (cents/bu -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "MILHO", "Milho em grãos", "ZC=F",
                UnidadeBolsaYahoo.BUSHEL_MILHO, 100.0,
                195.00, 1120.00, "CBOT Corn (cents/bu -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "TRIGO", "Trigo em grãos", "ZW=F",
                UnidadeBolsaYahoo.BUSHEL_SOJA_TRIGO, 100.0,
                225.00, 1295.00, "CBOT Wheat (cents/bu -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "CAFE", "Café em sacas", "KC=F",
                UnidadeBolsaYahoo.LIBRA_CENTS, 15.0,
                3235.00, 18600.00, "ICE Coffee Arabica (cents/lb -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "ACUCAR", "Açúcar VHP / Cristal", "SB=F",
                UnidadeBolsaYahoo.LIBRA_CENTS, 2.0,
                430.00, 2470.00, "ICE Sugar #11 (cents/lb -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "CARNE_BOVINA", "Carne bovina", "LE=F",
                UnidadeBolsaYahoo.LIBRA_CARNE_CENTS, 15.0,
                3895.00, 22400.00, "CME Live Cattle (cents/lb -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "COMBUSTIVEL_NAVAL", "Combustível naval", "HO=F",
                UnidadeBolsaYahoo.GALAO_DIESEL_USD, 25.0,
                835.00, 4800.00, "NYMEX Heating Oil / ULSD (USD/gal -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "MINERIO_FERRO", "Minério de ferro", "TIO=F",
                UnidadeBolsaYahoo.TONELADA_METRICA_USD, 10000.0,
                101.00, 580.00, "SGX/CME Iron Ore 62% Fe (USD/t -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "FERTILIZANTE", "Fertilizante químico", null,
                UnidadeBolsaYahoo.INDEXADO_USD_BRL, 0.0,
                426.00, 2450.00, "Índice NPK/Ureia FOB (USD/t × USD/BRL)"
        ));
        registrar(new DefinicaoCommodity(
                "ALGODAO", "Algodão em pluma", "CT=F",
                UnidadeBolsaYahoo.LIBRA_CENTS, 5.0,
                1560.00, 8970.00, "ICE Cotton #2 (cents/lb -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "COBRE", "Cobre metálico", "HG=F",
                UnidadeBolsaYahoo.LIBRA_USD, 50.0,
                9250.00, 53200.00, "COMEX Copper (USD/lb -> R$/t)"
        ));
        registrar(new DefinicaoCommodity(
                "PETROLEO", "Petróleo bruto (Brent)", "BZ=F",
                UnidadeBolsaYahoo.BARRIL_PETROLEO_USD, 10000.0,
                550.00, 3160.00, "ICE Brent Crude (USD/bbl -> R$/t)"
        ));
    }

    private CatalogoCommoditiesGratuitas() {
    }

    private static void registrar(DefinicaoCommodity def) {
        CATALOGO.put(def.getCodigoCanonic(), def);
    }

    public static Map<String, DefinicaoCommodity> listarCatalogo() {
        return Collections.unmodifiableMap(CATALOGO);
    }

    /**
     * Retorna true SOMENTE para commodities realmente reconhecidas no catalogo oficial
     * (ex.: ARROZ, SOJA, MILHO, TRIGO, CAFE, ACUCAR, CARNE_BOVINA, COMBUSTIVEL_NAVAL,
     * MINERIO_FERRO, FERTILIZANTE, ALGODAO, COBRE, PETROLEO).
     * Materiais fora do catalogo (ex.: "M4A1", pecas, equipamentos) sempre retornam false.
     */
    public static boolean possuiCommodityReconhecida(String codigoOuDescricao) {
        return buscarDefinicao(codigoOuDescricao) != null;
    }

    /**
     * Localiza a definicao da commodity pelo codigo normalizado ou descricao livre (ex.: "Arroz beneficiado",
     * "MILHO_EM_GRAOS", "Acucar cristal", "Diesel maritimo"). Retorna null se for material fora do catalogo.
     */
    public static DefinicaoCommodity buscarDefinicao(String codigoOuDescricao) {
        if (codigoOuDescricao == null || codigoOuDescricao.isBlank()) {
            return null;
        }
        String norm = normalizarTexto(codigoOuDescricao);
        DefinicaoCommodity exata = CATALOGO.get(norm);
        if (exata != null) {
            return exata;
        }

        if (norm.contains("ARROZ") || norm.contains("RICE")) return CATALOGO.get("ARROZ");
        if (norm.contains("SOJA") || norm.contains("SOY")) return CATALOGO.get("SOJA");
        if (norm.contains("MILHO") || norm.contains("CORN")) return CATALOGO.get("MILHO");
        if (norm.contains("TRIGO") || norm.contains("WHEAT")) return CATALOGO.get("TRIGO");
        if (norm.contains("CAFE") || norm.contains("COFFEE")) return CATALOGO.get("CAFE");
        if (norm.contains("ACUCAR") || norm.contains("SUGAR")) return CATALOGO.get("ACUCAR");
        if (norm.contains("CARNE") || norm.equals("BOI") || norm.startsWith("BOI_") || norm.endsWith("_BOI")
                || norm.contains("_BOI_") || norm.contains("CATTLE") || norm.contains("BOVIN")) {
            return CATALOGO.get("CARNE_BOVINA");
        }
        if (norm.contains("COMBUSTIVEL") || norm.contains("DIESEL") || norm.contains("BUNKER") || norm.contains("OLEO_DIESEL")) {
            return CATALOGO.get("COMBUSTIVEL_NAVAL");
        }
        if (norm.contains("MINERIO") || norm.contains("FERRO") || norm.contains("IRON")) return CATALOGO.get("MINERIO_FERRO");
        if (norm.contains("FERTILIZANTE") || norm.contains("UREIA") || norm.contains("NPK") || norm.contains("ADUBO")) {
            return CATALOGO.get("FERTILIZANTE");
        }
        if (norm.contains("ALGODAO") || norm.contains("COTTON")) return CATALOGO.get("ALGODAO");
        if (norm.contains("COBRE") || norm.contains("COPPER")) return CATALOGO.get("COBRE");
        if (norm.contains("PETROLEO") || norm.contains("BRENT") || norm.contains("CRUDE")) return CATALOGO.get("PETROLEO");

        return null;
    }

    public static String nomeAmigavel(String codigoOuDescricao, String fallbackDescricao) {
        DefinicaoCommodity def = buscarDefinicao(codigoOuDescricao);
        if (def != null) {
            return def.getNomeExibicao();
        }
        if (fallbackDescricao != null && !fallbackDescricao.isBlank()) {
            return fallbackDescricao.trim();
        }
        return codigoOuDescricao == null ? "Material geral" : codigoOuDescricao;
    }

    public static double precoReferenciaBrl(String codigoOuDescricao) {
        DefinicaoCommodity def = buscarDefinicao(codigoOuDescricao);
        return def != null ? def.getPrecoReferenciaBrlPorTonelada() : 0.0;
    }

    public static double precoReferenciaUsd(String codigoOuDescricao) {
        DefinicaoCommodity def = buscarDefinicao(codigoOuDescricao);
        return def != null ? def.getPrecoReferenciaUsdPorTonelada() : 0.0;
    }

    public static String normalizarTexto(String texto) {
        if (texto == null || texto.isBlank()) {
            return "GERAL";
        }
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toUpperCase(Locale.ROOT)
                .trim();
        return semAcento.replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
    }
}
