package Objects;

import java.text.Normalizer;

public class Carga {
    private static int idInitialize = 999;

    public static final String COR_PADRAO_PERIGOSA = "#1E293B";
    public static final String COR_PADRAO_COMUM = "#1D4E89";

    private final String idCarga;
    private String descricaoCarga;
    private double pesoCarga;
    private boolean isPerigosa;
    private String corHex;
    private String etiqueta;
    private String codigoCommodity;
    private Double precoManualTonelada;
    private String tickerCustomizado;

    public Carga(String descricaoCarga, double pesoCarga, boolean isPerigosa) {
        this(descricaoCarga, pesoCarga, isPerigosa, null, null);
    }

    public Carga(String descricaoCarga, double pesoCarga, boolean isPerigosa, String corHex, String etiqueta) {
        this(descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta, null, "");
    }

    public Carga(String descricaoCarga, double pesoCarga, boolean isPerigosa, String corHex, String etiqueta,
                 Double precoManualTonelada, String tickerCustomizado) {
        ++idInitialize;
        this.idCarga = "CX-" + idInitialize;
        this.descricaoCarga = descricaoCarga;
        this.pesoCarga = pesoCarga;
        this.isPerigosa = isPerigosa;
        this.codigoCommodity = normalizarCodigoCommodity(descricaoCarga);
        this.corHex = isCorHexValida(corHex) ? corHex.toUpperCase() : definirCorPadrao(this.codigoCommodity, isPerigosa);
        this.etiqueta = (etiqueta != null && !etiqueta.isBlank()) ? etiqueta.trim() : descricaoCarga;
        this.precoManualTonelada = (precoManualTonelada != null && precoManualTonelada > 0) ? precoManualTonelada : null;
        this.tickerCustomizado = (tickerCustomizado != null) ? tickerCustomizado.trim() : "";
    }

    private Carga(String idCarga, String descricaoCarga, double pesoCarga, boolean isPerigosa,
                  String corHex, String etiqueta, String codigoCommodity,
                  Double precoManualTonelada, String tickerCustomizado) {
        this.idCarga = idCarga;
        this.descricaoCarga = descricaoCarga;
        this.pesoCarga = pesoCarga;
        this.isPerigosa = isPerigosa;
        this.codigoCommodity = (codigoCommodity != null && !codigoCommodity.isBlank())
                ? normalizarCodigoCommodity(codigoCommodity)
                : normalizarCodigoCommodity(descricaoCarga);
        this.corHex = isCorHexValida(corHex) ? corHex.toUpperCase() : definirCorPadrao(this.codigoCommodity, isPerigosa);
        this.etiqueta = (etiqueta != null && !etiqueta.isBlank()) ? etiqueta.trim() : descricaoCarga;
        this.precoManualTonelada = (precoManualTonelada != null && precoManualTonelada > 0) ? precoManualTonelada : null;
        this.tickerCustomizado = (tickerCustomizado != null) ? tickerCustomizado.trim() : "";
        sincronizarContadorId(idCarga);
    }

    public static Carga reconstruir(String idCarga, String descricaoCarga, double pesoCarga, boolean isPerigosa,
                                    String corHex, String etiqueta, String codigoCommodity) {
        return reconstruir(idCarga, descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta, codigoCommodity, null, "");
    }

    public static Carga reconstruir(String idCarga, String descricaoCarga, double pesoCarga, boolean isPerigosa,
                                    String corHex, String etiqueta, String codigoCommodity,
                                    Double precoManualTonelada, String tickerCustomizado) {
        if (idCarga == null || idCarga.isBlank()) {
            return new Carga(descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta, precoManualTonelada, tickerCustomizado);
        }
        return new Carga(idCarga.trim(), descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta, codigoCommodity,
                precoManualTonelada, tickerCustomizado);
    }

    private static void sincronizarContadorId(String idCarga) {
        if (idCarga != null && idCarga.startsWith("CX-")) {
            try {
                int num = Integer.parseInt(idCarga.substring(3).trim());
                if (num > idInitialize) {
                    idInitialize = num;
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public static String normalizarCodigoCommodity(String descricao) {
        if (descricao == null || descricao.isBlank()) {
            return "GERAL";
        }
        String semAcento = Normalizer.normalize(descricao, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toUpperCase()
                .trim();

        if (semAcento.contains("MINERIO")) return "MINERIO_FERRO";
        if (semAcento.contains("SOJA")) return "SOJA";
        if (semAcento.contains("CARNE")) return "CARNE_BOVINA";
        if (semAcento.contains("COMBUSTIVEL")) return "COMBUSTIVEL_NAVAL";
        if (semAcento.contains("CAFE")) return "CAFE";
        if (semAcento.contains("ARROZ")) return "ARROZ";
        if (semAcento.contains("FERTILIZANTE")) return "FERTILIZANTE";

        return semAcento.replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private static String definirCorPadrao(String codigoCommodity, boolean perigosa) {
        if (perigosa) {
            return COR_PADRAO_PERIGOSA;
        }
        return switch (codigoCommodity) {
            case "ARROZ" -> "#0F766E";
            case "CARNE_BOVINA" -> "#475569";
            case "FERTILIZANTE" -> "#7C2D2B";
            default -> COR_PADRAO_COMUM;
        };
    }

    public static boolean isCorHexValida(String corHex) {
        return corHex != null && corHex.matches("^#[0-9A-Fa-f]{6}$");
    }

    public String getIdCarga() {
        return idCarga;
    }

    public String getDescricaoCarga() {
        return descricaoCarga;
    }

    public boolean setDescricaoCarga(String novaDescricao) {
        if (novaDescricao == null || novaDescricao.isBlank()) {
            return false;
        }
        this.descricaoCarga = novaDescricao.trim();
        this.codigoCommodity = normalizarCodigoCommodity(this.descricaoCarga);
        return true;
    }

    public double getPesoCarga() {
        return pesoCarga;
    }

    public boolean isPerigosa() {
        return isPerigosa;
    }

    public void setPerigosa(boolean perigosa) {
        this.isPerigosa = perigosa;
    }

    public String getCorHex() {
        return corHex;
    }

    public boolean setCorHex(String novaCorHex) {
        if (!isCorHexValida(novaCorHex)) {
            return false;
        }
        this.corHex = novaCorHex.toUpperCase();
        return true;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public boolean setEtiqueta(String novaEtiqueta) {
        if (novaEtiqueta == null || novaEtiqueta.isBlank()) {
            return false;
        }
        this.etiqueta = novaEtiqueta.trim();
        return true;
    }

    public String getCodigoCommodity() {
        return codigoCommodity;
    }

    public boolean setCodigoCommodity(String codigoCommodity) {
        if (codigoCommodity == null || codigoCommodity.isBlank()) {
            return false;
        }
        this.codigoCommodity = normalizarCodigoCommodity(codigoCommodity);
        return true;
    }

    public boolean setPesoCarga(double novoPesoCarga) {
        if (novoPesoCarga > 0) {
            this.pesoCarga = novoPesoCarga;
            return true;
        }
        return false;
    }

    public Double getPrecoManualTonelada() {
        return precoManualTonelada;
    }

    public void setPrecoManualTonelada(Double precoManualTonelada) {
        if (precoManualTonelada != null && precoManualTonelada > 0) {
            this.precoManualTonelada = precoManualTonelada;
        } else {
            this.precoManualTonelada = null;
        }
    }

    public boolean possuiPrecoManual() {
        return precoManualTonelada != null && precoManualTonelada > 0;
    }

    public String getTickerCustomizado() {
        return tickerCustomizado != null ? tickerCustomizado : "";
    }

    public void setTickerCustomizado(String tickerCustomizado) {
        this.tickerCustomizado = (tickerCustomizado != null) ? tickerCustomizado.trim() : "";
    }

    public boolean personalizar(String novaCorHex, String novaEtiqueta, Boolean novaPerigosa) {
        boolean alterado = false;
        if (novaCorHex != null && setCorHex(novaCorHex)) {
            alterado = true;
        }
        if (novaEtiqueta != null && setEtiqueta(novaEtiqueta)) {
            alterado = true;
        }
        if (novaPerigosa != null) {
            this.isPerigosa = novaPerigosa;
            alterado = true;
        }
        return alterado;
    }

    @Override
    public String toString() {
        String classificacao = isPerigosa ? "Perigosa" : "Comum";
        return String.format("%s - %s (%.2f t | %s | %s)", idCarga, descricaoCarga, pesoCarga, classificacao, corHex);
    }
}
