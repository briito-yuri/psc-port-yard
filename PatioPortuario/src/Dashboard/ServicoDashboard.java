package Dashboard;

import Api.CotacaoMaterial;
import Api.GerenciadorApisCotacao;
import Gerenciadoras.AuditoriaPorto;
import Gerenciadoras.GestorPatio;
import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ServicoDashboard {
    public static final String ESCOPO_TODOS = "TODOS";
    public static final String ESCOPO_CAIS = "CAIS";

    /**
     * Comportamento de filtro toggle do Dashboard:
     * - 1o clique em um card (ex.: "NAV-1" ou "CAIS") -> isola apenas aquele escopo
     * - 2o clique no mesmo card ja selecionado -> volta automaticamente para "TODOS" (todos os navios + cais)
     */
    public String alternarFiltroEscopo(String escopoAtual, String idCardClicado) {
        if (idCardClicado == null || idCardClicado.isBlank()) {
            LoggerPorto.dashboard(
                    CategoriaLog.DASHBOARD,
                    "ServicoDashboard",
                    "Filtro toggle do Dashboard redefinido",
                    "Card vazio -> Escopo restaurado para TODOS"
            );
            return ESCOPO_TODOS;
        }
        String clicadoNorm = idCardClicado.trim().toUpperCase();
        String atualNorm = (escopoAtual == null || escopoAtual.isBlank())
                ? ESCOPO_TODOS : escopoAtual.trim().toUpperCase();

        String novoEscopo = atualNorm.equals(clicadoNorm) ? ESCOPO_TODOS : clicadoNorm;
        LoggerPorto.dashboard(
                CategoriaLog.DASHBOARD,
                "ServicoDashboard",
                "Filtro toggle do Dashboard alternado",
                "Anterior: " + atualNorm + " · Card clicado: " + clicadoNorm + " -> Novo escopo: " + novoEscopo
        );
        return novoEscopo;
    }

    public ResumoDashboard gerarDashboard(GestorPatio gestor, GerenciadorApisCotacao apiManager) {
        return gerarDashboard(gestor, apiManager, ESCOPO_TODOS);
    }

    public ResumoDashboard gerarDashboard(GestorPatio gestor, GerenciadorApisCotacao apiManager, String escopoFiltro) {
        String escopo = (escopoFiltro == null || escopoFiltro.isBlank())
                ? ESCOPO_TODOS : escopoFiltro.trim().toUpperCase();

        // Garante cotacoes sincronizadas SOMENTE com os materiais cadastrados no terminal
        List<CotacaoMaterial> cotacoesAtivas = apiManager.sincronizarApenasCargasCadastradas(gestor);

        // 1. Card do Cais / Patio (SEMPRE FIXO NO TOPO!)
        List<Carga> cargasCais = gestor.listarCargasPatio();
        double toneladasCais = gestor.pesoTotalPatio();
        double valorCais = apiManager.calcularValorPatio(gestor);
        List<String> resumoCais = new ArrayList<>();
        for (Carga c : cargasCais) {
            resumoCais.add(String.format("%s · %s (%.2f t · R$ %.2f)",
                    c.getIdCarga(), c.getDescricaoCarga(), c.getPesoCarga(), apiManager.calcularValorCarga(c)));
        }
        ResumoEscopoCard cardCaisFixo = new ResumoEscopoCard(
                ESCOPO_CAIS,
                "Cais / Pátio de Espera",
                String.format("%.2f t · %d contêineres no chão · Fixo no topo", toneladasCais, cargasCais.size()),
                true,
                toneladasCais,
                0,
                0,
                valorCais,
                cargasCais.size(),
                "#D97706",
                resumoCais
        );

        // 2. Cards dos Navios ordenados numericamente (NAV-1, NAV-2, NAV-3, NAV-4...)
        List<ResumoEscopoCard> cardsNavios = new ArrayList<>();
        double toneladasEmbarcadas = 0;
        double valorEmbarcado = 0;

        for (Navio navio : gestor.listarNaviosOrdenados()) {
            double pesoNavio = navio.pesoAtualNavio();
            double limite90 = AuditoriaPorto.limiteSeguroNavio(navio);
            double pct = navio.percentualOcupacaoMargem(AuditoriaPorto.getMargemSegura());
            double valorNavio = apiManager.calcularValorNavio(navio);

            toneladasEmbarcadas += pesoNavio;
            valorEmbarcado += valorNavio;

            List<String> cargasNavioResumo = new ArrayList<>();
            for (Carga c : navio.getCargasNavio()) {
                cargasNavioResumo.add(String.format("%s · %s (%.2f t · R$ %.2f)",
                        c.getIdCarga(), c.getDescricaoCarga(), c.getPesoCarga(), apiManager.calcularValorCarga(c)));
            }

            cardsNavios.add(new ResumoEscopoCard(
                    navio.getIdNavio(),
                    navio.getIdNavio() + " · " + navio.getNome(),
                    String.format("%s · %.2f / %.2f t (%.1f%%)", navio.getBerco(), pesoNavio, limite90, pct),
                    false,
                    pesoNavio,
                    limite90,
                    pct,
                    valorNavio,
                    navio.quantidadeCargasNavio(),
                    navio.getCorCascoHex(),
                    cargasNavioResumo
            ));
        }

        // 3. Coleta as cargas pertencentes ao escopo selecionado (TODOS, CAIS ou um NAV-X especifico)
        List<CargaComLocal> cargasFiltradas = new ArrayList<>();
        if (ESCOPO_TODOS.equals(escopo) || ESCOPO_CAIS.equals(escopo)) {
            for (Carga c : cargasCais) {
                cargasFiltradas.add(new CargaComLocal(c, "Cais"));
            }
        }
        for (Navio navio : gestor.listarNaviosOrdenados()) {
            if (ESCOPO_TODOS.equals(escopo) || navio.getIdNavio().equalsIgnoreCase(escopo)) {
                for (Carga c : navio.getCargasNavio()) {
                    cargasFiltradas.add(new CargaComLocal(c, navio.getIdNavio()));
                }
            }
        }

        // 4. Agrupa por tipo de material (tabela + grafico de pizza % + grafico de colunas R$)
        Map<String, AcumuladorMaterial> agrupado = new LinkedHashMap<>();
        double toneladasEscopo = 0;
        double valorEscopo = 0;

        for (CargaComLocal item : cargasFiltradas) {
            Carga c = item.carga;
            String cod = c.getCodigoCommodity();
            CotacaoMaterial cot = apiManager.obterCotacao(cod);
            double valorCarga = apiManager.calcularValorCarga(c);
            boolean temManual = c.getPrecoManualTonelada() != null && c.getPrecoManualTonelada() > 0;
            boolean semCotAuto = !temManual && (cot == null || cot.isSemCotacaoAutomatica());
            double precoUnitarioEfetivo = temManual
                    ? c.getPrecoManualTonelada()
                    : (cot != null && !cot.isSemCotacaoAutomatica() ? cot.getPrecoPorToneladaBrl() : 0.0);

            toneladasEscopo += c.getPesoCarga();
            valorEscopo += valorCarga;

            AcumuladorMaterial acc = agrupado.computeIfAbsent(cod, k -> new AcumuladorMaterial(
                    cod,
                    GerenciadorApisCotacao.nomeAmigavelMaterial(cod, c.getDescricaoCarga()),
                    precoUnitarioEfetivo,
                    c.getCorHex()
            ));
            acc.toneladas += c.getPesoCarga();
            acc.valorBrl += valorCarga;
            acc.possuiPerigosa = acc.possuiPerigosa || c.isPerigosa();
            if (temManual && acc.precoManualTonelada == null) {
                acc.precoManualTonelada = c.getPrecoManualTonelada();
            }
            acc.todasSemCotacaoAutomatica = acc.todasSemCotacaoAutomatica && semCotAuto;
            acc.locais.add(item.local);
        }

        List<ResumoMaterial> materiaisPorTipo = new ArrayList<>();
        for (AcumuladorMaterial acc : agrupado.values()) {
            double pctVolume = toneladasEscopo > 0 ? (acc.toneladas / toneladasEscopo) * 100.0 : 0.0;
            double precoMedioEfetivo = acc.toneladas > 0 && acc.valorBrl > 0
                    ? (acc.valorBrl / acc.toneladas)
                    : acc.precoPorTonelada;
            materiaisPorTipo.add(new ResumoMaterial(
                    acc.codigo,
                    acc.nome,
                    acc.toneladas,
                    pctVolume,
                    precoMedioEfetivo,
                    acc.valorBrl,
                    acc.possuiPerigosa,
                    acc.corHex,
                    new ArrayList<>(acc.locais),
                    acc.todasSemCotacaoAutomatica,
                    acc.precoManualTonelada
            ));
        }
        // Ordena por maior volume (toneladas) para a tabela e grafico de pizza
        materiaisPorTipo.sort(Comparator.comparingDouble(ResumoMaterial::getToneladas).reversed());

        double ticketMedio = toneladasEscopo > 0 ? (valorEscopo / toneladasEscopo) : 0.0;

        LoggerPorto.dashboard(
                CategoriaLog.DASHBOARD,
                "ServicoDashboard",
                "Dashboard financeiro e operacional gerado",
                String.format("Escopo: %s · Valor total: R$ %,.2f · Volume: %.2f t · Materiais: %d · Navios: %d · API: %s",
                        escopo, valorEscopo, toneladasEscopo, materiaisPorTipo.size(),
                        cardsNavios.size(), apiManager.getStatusCurtoTopbar())
        );

        return new ResumoDashboard(
                escopo,
                apiManager.getStatusCompletoDashboard(),
                valorEscopo,
                valorEmbarcado,
                valorCais,
                toneladasEscopo,
                toneladasEmbarcadas,
                toneladasCais,
                ticketMedio,
                cardCaisFixo,
                cardsNavios,
                materiaisPorTipo,
                cotacoesAtivas
        );
    }

    private static class CargaComLocal {
        final Carga carga;
        final String local;

        CargaComLocal(Carga carga, String local) {
            this.carga = carga;
            this.local = local;
        }
    }

    private static class AcumuladorMaterial {
        final String codigo;
        final String nome;
        final double precoPorTonelada;
        final String corHex;
        double toneladas = 0;
        double valorBrl = 0;
        boolean possuiPerigosa = false;
        boolean todasSemCotacaoAutomatica = true;
        Double precoManualTonelada = null;
        final Set<String> locais = new LinkedHashSet<>();

        AcumuladorMaterial(String codigo, String nome, double precoPorTonelada, String corHex) {
            this.codigo = codigo;
            this.nome = nome;
            this.precoPorTonelada = precoPorTonelada;
            this.corHex = corHex;
        }
    }
}
