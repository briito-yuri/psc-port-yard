package Api;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class CotacaoMaterial {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final String codigoCommodity;
    private final String nomeExibicao;
    private final double precoPorToneladaBrl;
    private final String fonteApi;
    private final LocalDateTime atualizadoEm;
    private final boolean origemOnline;
    private final String tickerUtilizado;
    private final boolean semCotacaoAutomatica;

    public CotacaoMaterial(String codigoCommodity, String nomeExibicao, double precoPorToneladaBrl, String fonteApi) {
        this(codigoCommodity, nomeExibicao, precoPorToneladaBrl, fonteApi, LocalDateTime.now(), false, "", false);
    }

    public CotacaoMaterial(String codigoCommodity, String nomeExibicao, double precoPorToneladaBrl, String fonteApi, LocalDateTime atualizadoEm) {
        this(codigoCommodity, nomeExibicao, precoPorToneladaBrl, fonteApi, atualizadoEm, false, "", false);
    }

    public CotacaoMaterial(String codigoCommodity, String nomeExibicao, double precoPorToneladaBrl, String fonteApi, LocalDateTime atualizadoEm, boolean origemOnline, String tickerUtilizado) {
        this(codigoCommodity, nomeExibicao, precoPorToneladaBrl, fonteApi, atualizadoEm, origemOnline, tickerUtilizado, false);
    }

    public CotacaoMaterial(String codigoCommodity, String nomeExibicao, double precoPorToneladaBrl, String fonteApi,
                           LocalDateTime atualizadoEm, boolean origemOnline, String tickerUtilizado,
                           boolean semCotacaoAutomatica) {
        this.codigoCommodity = codigoCommodity;
        this.nomeExibicao = nomeExibicao;
        this.precoPorToneladaBrl = semCotacaoAutomatica ? 0.0 : Math.max(0, precoPorToneladaBrl);
        this.fonteApi = fonteApi == null ? (semCotacaoAutomatica ? "Sem cotação automática (API)" : "Referência Local") : fonteApi;
        this.atualizadoEm = atualizadoEm == null ? LocalDateTime.now() : atualizadoEm;
        this.origemOnline = !semCotacaoAutomatica && origemOnline;
        this.tickerUtilizado = tickerUtilizado == null ? "" : tickerUtilizado.trim();
        this.semCotacaoAutomatica = semCotacaoAutomatica;
    }

    public String getCodigoCommodity() {
        return codigoCommodity;
    }

    public String getNomeExibicao() {
        return nomeExibicao;
    }

    public double getPrecoPorToneladaBrl() {
        return precoPorToneladaBrl;
    }

    public double getPrecoPorQuiloBrl() {
        return precoPorToneladaBrl / 1000.0;
    }

    public String getFonteApi() {
        return fonteApi;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public boolean isOrigemOnline() {
        return origemOnline;
    }

    public String getTickerUtilizado() {
        return tickerUtilizado;
    }

    public boolean isSemCotacaoAutomatica() {
        return semCotacaoAutomatica;
    }

    public boolean estaExpirada(int ttlMinutos) {
        if (atualizadoEm == null) {
            return true;
        }
        int ttlEfetivo = Math.max(1, ttlMinutos);
        long minutosPassados = Duration.between(atualizadoEm, LocalDateTime.now()).toMinutes();
        return minutosPassados >= ttlEfetivo;
    }

    public double calcularValor(double toneladas) {
        if (semCotacaoAutomatica || toneladas <= 0 || precoPorToneladaBrl <= 0) {
            return 0.0;
        }
        return toneladas * precoPorToneladaBrl;
    }

    @Override
    public String toString() {
        if (semCotacaoAutomatica) {
            return String.format("%s: Sem cotação automática (R$ 0.00/t) [%s · %s]", nomeExibicao, fonteApi, atualizadoEm.format(FMT));
        }
        return String.format("%s: R$ %.2f/t (R$ %.2f/kg) [%s · %s]", nomeExibicao, precoPorToneladaBrl, getPrecoPorQuiloBrl(), fonteApi, atualizadoEm.format(FMT));
    }
}
