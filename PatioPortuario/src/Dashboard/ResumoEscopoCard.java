package Dashboard;

import java.util.ArrayList;
import java.util.List;

public class ResumoEscopoCard {
    private final String idEscopo; // "CAIS", "NAV-1", "NAV-2", ...
    private final String titulo;
    private final String subtitulo;
    private final boolean fixoNoTopo;
    private final double toneladasAtuais;
    private final double limiteSeguro;
    private final double percentualMargem;
    private final double valorTotalBrl;
    private final int quantidadeCargas;
    private final String corTopoHex;
    private final List<String> cargasResumo;

    public ResumoEscopoCard(String idEscopo, String titulo, String subtitulo, boolean fixoNoTopo,
                            double toneladasAtuais, double limiteSeguro, double percentualMargem,
                            double valorTotalBrl, int quantidadeCargas, String corTopoHex,
                            List<String> cargasResumo) {
        this.idEscopo = idEscopo;
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        this.fixoNoTopo = fixoNoTopo;
        this.toneladasAtuais = toneladasAtuais;
        this.limiteSeguro = limiteSeguro;
        this.percentualMargem = percentualMargem;
        this.valorTotalBrl = valorTotalBrl;
        this.quantidadeCargas = quantidadeCargas;
        this.corTopoHex = corTopoHex;
        this.cargasResumo = new ArrayList<>(cargasResumo);
    }

    public String getIdEscopo() {
        return idEscopo;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getSubtitulo() {
        return subtitulo;
    }

    public boolean isFixoNoTopo() {
        return fixoNoTopo;
    }

    public double getToneladasAtuais() {
        return toneladasAtuais;
    }

    public double getLimiteSeguro() {
        return limiteSeguro;
    }

    public double getPercentualMargem() {
        return percentualMargem;
    }

    public double getValorTotalBrl() {
        return valorTotalBrl;
    }

    public int getQuantidadeCargas() {
        return quantidadeCargas;
    }

    public String getCorTopoHex() {
        return corTopoHex;
    }

    public List<String> getCargasResumo() {
        return new ArrayList<>(cargasResumo);
    }

    @Override
    public String toString() {
        String tag = fixoNoTopo ? "[FIXO NO TOPO] " : "";
        return String.format("%s%s (%s) | %.2f t | R$ %.2f | %d cargas",
                tag, titulo, idEscopo, toneladasAtuais, valorTotalBrl, quantidadeCargas);
    }
}
