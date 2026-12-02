package Dashboard;

import java.util.ArrayList;
import java.util.List;

public class ResumoMaterial {
    private final String codigoCommodity;
    private final String nomeMaterial;
    private final double toneladas;
    private final double percentualVolume;
    private final double precoPorTonelada;
    private final double precoPorQuilo;
    private final double valorTotalBrl;
    private final boolean possuiPerigosa;
    private final String corHex;
    private final List<String> locais;
    private final boolean semCotacaoAutomatica;
    private final Double precoManualTonelada;

    public ResumoMaterial(String codigoCommodity, String nomeMaterial, double toneladas,
                          double percentualVolume, double precoPorTonelada, double valorTotalBrl,
                          boolean possuiPerigosa, String corHex, List<String> locais) {
        this(codigoCommodity, nomeMaterial, toneladas, percentualVolume, precoPorTonelada,
                valorTotalBrl, possuiPerigosa, corHex, locais, false, null);
    }

    public ResumoMaterial(String codigoCommodity, String nomeMaterial, double toneladas,
                          double percentualVolume, double precoPorTonelada, double valorTotalBrl,
                          boolean possuiPerigosa, String corHex, List<String> locais,
                          boolean semCotacaoAutomatica, Double precoManualTonelada) {
        this.codigoCommodity = codigoCommodity;
        this.nomeMaterial = nomeMaterial;
        this.toneladas = toneladas;
        this.percentualVolume = percentualVolume;
        this.precoPorTonelada = precoPorTonelada;
        this.precoPorQuilo = precoPorTonelada / 1000.0;
        this.valorTotalBrl = valorTotalBrl;
        this.possuiPerigosa = possuiPerigosa;
        this.corHex = corHex;
        this.locais = new ArrayList<>(locais);
        this.semCotacaoAutomatica = semCotacaoAutomatica;
        this.precoManualTonelada = (precoManualTonelada != null && precoManualTonelada > 0)
                ? precoManualTonelada : null;
    }

    public String getCodigoCommodity() {
        return codigoCommodity;
    }

    public String getNomeMaterial() {
        return nomeMaterial;
    }

    public double getToneladas() {
        return toneladas;
    }

    public double getPercentualVolume() {
        return percentualVolume;
    }

    public double getPrecoPorTonelada() {
        return precoPorTonelada;
    }

    public double getPrecoPorQuilo() {
        return precoPorQuilo;
    }

    public double getValorTotalBrl() {
        return valorTotalBrl;
    }

    public boolean isPossuiPerigosa() {
        return possuiPerigosa;
    }

    public String getCorHex() {
        return corHex;
    }

    public List<String> getLocais() {
        return new ArrayList<>(locais);
    }

    public String getLocaisFormatado() {
        return String.join(", ", locais);
    }

    public boolean isSemCotacaoAutomatica() {
        return semCotacaoAutomatica;
    }

    public Double getPrecoManualTonelada() {
        return precoManualTonelada;
    }

    @Override
    public String toString() {
        return String.format("%-20s | %8.2f t (%5.1f%%) | R$ %9.2f/t | R$ %13.2f | [%s]%s",
                nomeMaterial, toneladas, percentualVolume, precoPorTonelada, valorTotalBrl,
                getLocaisFormatado(), possuiPerigosa ? " IMO" : "");
    }
}
