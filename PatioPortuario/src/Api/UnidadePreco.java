package Api;

public enum UnidadePreco {
    REAIS_POR_TONELADA("R$/t", 1.0),
    REAIS_POR_QUILO("R$/kg", 1000.0);

    private final String simbolo;
    private final double fatorParaTonelada;

    UnidadePreco(String simbolo, double fatorParaTonelada) {
        this.simbolo = simbolo;
        this.fatorParaTonelada = fatorParaTonelada;
    }

    public String getSimbolo() {
        return simbolo;
    }

    public double converterParaTonelada(double valorNaUnidade) {
        return valorNaUnidade * fatorParaTonelada;
    }

    public double converterParaQuilo(double valorPorTonelada) {
        return valorPorTonelada / 1000.0;
    }
}
