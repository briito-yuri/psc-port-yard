package Dashboard;

import Api.CotacaoMaterial;

import java.util.ArrayList;
import java.util.List;

public class ResumoDashboard {
    private final String escopoAtivo; // "TODOS", "CAIS", "NAV-1", ...
    private final String statusApiFormatado;
    private final double valorTotalEscopoBrl;
    private final double valorEmbarcadoNaviosBrl;
    private final double valorNoCaisBrl;
    private final double toneladasTotaisEscopo;
    private final double toneladasEmbarcadas;
    private final double toneladasNoCais;
    private final double ticketMedioPorTonelada;
    private final ResumoEscopoCard cardCaisFixo;
    private final List<ResumoEscopoCard> cardsNaviosOrdenados;
    private final List<ResumoMaterial> materiaisPorTipo;
    private final List<CotacaoMaterial> cotacoesApenasCadastrados;

    public ResumoDashboard(String escopoAtivo, String statusApiFormatado,
                           double valorTotalEscopoBrl, double valorEmbarcadoNaviosBrl, double valorNoCaisBrl,
                           double toneladasTotaisEscopo, double toneladasEmbarcadas, double toneladasNoCais,
                           double ticketMedioPorTonelada, ResumoEscopoCard cardCaisFixo,
                           List<ResumoEscopoCard> cardsNaviosOrdenados,
                           List<ResumoMaterial> materiaisPorTipo,
                           List<CotacaoMaterial> cotacoesApenasCadastrados) {
        this.escopoAtivo = escopoAtivo;
        this.statusApiFormatado = statusApiFormatado;
        this.valorTotalEscopoBrl = valorTotalEscopoBrl;
        this.valorEmbarcadoNaviosBrl = valorEmbarcadoNaviosBrl;
        this.valorNoCaisBrl = valorNoCaisBrl;
        this.toneladasTotaisEscopo = toneladasTotaisEscopo;
        this.toneladasEmbarcadas = toneladasEmbarcadas;
        this.toneladasNoCais = toneladasNoCais;
        this.ticketMedioPorTonelada = ticketMedioPorTonelada;
        this.cardCaisFixo = cardCaisFixo;
        this.cardsNaviosOrdenados = new ArrayList<>(cardsNaviosOrdenados);
        this.materiaisPorTipo = new ArrayList<>(materiaisPorTipo);
        this.cotacoesApenasCadastrados = new ArrayList<>(cotacoesApenasCadastrados);
    }

    public String getEscopoAtivo() {
        return escopoAtivo;
    }

    public String getStatusApiFormatado() {
        return statusApiFormatado;
    }

    public double getValorTotalEscopoBrl() {
        return valorTotalEscopoBrl;
    }

    public double getValorEmbarcadoNaviosBrl() {
        return valorEmbarcadoNaviosBrl;
    }

    public double getValorNoCaisBrl() {
        return valorNoCaisBrl;
    }

    public double getToneladasTotaisEscopo() {
        return toneladasTotaisEscopo;
    }

    public double getToneladasEmbarcadas() {
        return toneladasEmbarcadas;
    }

    public double getToneladasNoCais() {
        return toneladasNoCais;
    }

    public double getTicketMedioPorTonelada() {
        return ticketMedioPorTonelada;
    }

    public ResumoEscopoCard getCardCaisFixo() {
        return cardCaisFixo;
    }

    public List<ResumoEscopoCard> getCardsNaviosOrdenados() {
        return new ArrayList<>(cardsNaviosOrdenados);
    }

    public List<ResumoMaterial> getMateriaisPorTipo() {
        return new ArrayList<>(materiaisPorTipo);
    }

    public List<CotacaoMaterial> getCotacoesApenasCadastrados() {
        return new ArrayList<>(cotacoesApenasCadastrados);
    }
}
