package Logs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Motor central de logs do PSC Porto (thread-safe, 100% Java puro).
 *
 * Recursos:
 * - Saida colorida (ANSI) e alinhada por colunas em tempo real no terminal.
 * - Persistencia imediata (com flush em disco a cada evento) em log.md no formato
 *   GitHub-Flavored Markdown com painel de resumo geral, tabela cronologica por sessao
 *   e preservacao integra do historico de sessoes anteriores.
 */
public final class LoggerPorto {
    private static final Object LOCK = new Object();

    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final String MARCADOR_HISTORICO_INICIO = "<!-- PSC-HISTORICO-INICIO -->";
    private static final String MARCADOR_HISTORICO_FIM = "<!-- PSC-HISTORICO-FIM -->";
    private static final Pattern PADRAO_META = Pattern.compile("<!--\\s*PSC-META\\s+([^>]+?)\\s*-->");
    private static final Pattern PADRAO_PAR_META = Pattern.compile("([a-zA-Z0-9_]+)=([0-9]+)");
    private static final Pattern PADRAO_SESSAO_TITULO = Pattern.compile("(?m)^##\\s+.*Sessão\\s+#(\\d+)");

    private static boolean sessaoAtiva = false;
    private static boolean sessaoFinalizada = false;
    private static int numeroSessaoAtual = 0;
    private static String origemSessaoAtual = "Execução do Sistema";
    private static LocalDateTime inicioSessaoAtual = null;
    private static LocalDateTime fimSessaoAtual = null;
    private static String operadorAtual = "SISTEMA";
    private static String ultimoOperadorRegistrado = "SISTEMA";
    private static long sequencialEventoSessao = 0;

    private static final List<EventoLog> eventosSessaoAtual = new ArrayList<>();
    private static final EnumMap<NivelLog, Long> contadoresSessaoAtual = new EnumMap<>(NivelLog.class);
    private static final EnumMap<NivelLog, Long> contadoresAnteriores = new EnumMap<>(NivelLog.class);
    private static final Set<String> operadoresSessaoAtual = new LinkedHashSet<>();

    private static int sessoesAnteriores = 0;
    private static long eventosAnteriores = 0;
    private static long bloqueiosSessaoAtual = 0;
    private static String historicoSessoesAnteriores = "";

    static {
        for (NivelLog n : NivelLog.values()) {
            contadoresSessaoAtual.put(n, 0L);
            contadoresAnteriores.put(n, 0L);
        }
    }

    private LoggerPorto() {
    }

    // ==================== CICLO DE VIDA DA SESSAO ====================

    public static void iniciarSessao(String origem) {
        synchronized (LOCK) {
            if (sessaoAtiva && !sessaoFinalizada) {
                finalizarSessaoInterno();
            }

            carregarHistoricoExistente();

            numeroSessaoAtual = sessoesAnteriores + 1;
            origemSessaoAtual = (origem == null || origem.isBlank()) ? "Execução do Sistema" : origem.trim();
            inicioSessaoAtual = LocalDateTime.now();
            fimSessaoAtual = null;
            sessaoAtiva = true;
            sessaoFinalizada = false;
            sequencialEventoSessao = 0;
            bloqueiosSessaoAtual = 0;
            eventosSessaoAtual.clear();
            operadoresSessaoAtual.clear();
            for (NivelLog n : NivelLog.values()) {
                contadoresSessaoAtual.put(n, 0L);
            }
            operadorAtual = "SISTEMA";
            operadoresSessaoAtual.add("SISTEMA");

            imprimirBannerInicio();
            registrarInterno(
                    NivelLog.INFO,
                    CategoriaLog.SISTEMA,
                    "LoggerPorto",
                    "Sessão operacional iniciada",
                    "Sessão #" + numeroSessaoAtual + " · Origem: " + origemSessaoAtual
                            + " · Arquivo de log: " + ConfiguracaoLog.getCaminhoArquivoLog().getFileName(),
                    true
            );
        }
    }

    public static void finalizarSessao() {
        synchronized (LOCK) {
            if (!sessaoAtiva) {
                return;
            }
            finalizarSessaoInterno();
        }
    }

    private static void finalizarSessaoInterno() {
        fimSessaoAtual = LocalDateTime.now();
        String duracao = formatarDuracao(inicioSessaoAtual, fimSessaoAtual);

        registrarInterno(
                NivelLog.INFO,
                CategoriaLog.SISTEMA,
                "LoggerPorto",
                "Sessão operacional encerrada",
                String.format("Sessão #%d finalizada · Duração: %s · Eventos: %d · Bloqueios (Segurança/90%%): %d",
                        numeroSessaoAtual, duracao, eventosSessaoAtual.size() + 1, bloqueiosSessaoAtual),
                true
        );

        sessaoFinalizada = true;
        sessaoAtiva = false;
        persistirLogMarkdown();
        imprimirBannerFim(duracao);
    }

    // ==================== CONTROLE DE OPERADOR ====================

    public static void definirOperadorAtual(String operador) {
        synchronized (LOCK) {
            if (operador == null || operador.isBlank()) {
                operadorAtual = "SISTEMA";
            } else {
                operadorAtual = operador.trim();
            }
            ultimoOperadorRegistrado = operadorAtual;
            operadoresSessaoAtual.add(operadorAtual);
        }
    }

    public static void limparOperadorAtual() {
        synchronized (LOCK) {
            operadorAtual = "SISTEMA";
        }
    }

    public static String getOperadorAtual() {
        synchronized (LOCK) {
            return operadorAtual;
        }
    }

    public static int getNumeroSessaoAtual() {
        synchronized (LOCK) {
            return numeroSessaoAtual;
        }
    }

    public static List<EventoLog> getEventosSessaoAtual() {
        synchronized (LOCK) {
            return new ArrayList<>(eventosSessaoAtual);
        }
    }

    // ==================== REGISTRO DE EVENTOS ====================

    public static EventoLog registrar(NivelLog nivel, CategoriaLog categoria, String modulo,
                                      String acao, String detalhes) {
        NivelLog n = nivel != null ? nivel : NivelLog.INFO;
        return registrar(n, categoria, modulo, acao, detalhes, n.isSucessoPadrao());
    }

    public static EventoLog registrar(NivelLog nivel, CategoriaLog categoria, String modulo,
                                      String acao, String detalhes, boolean sucesso) {
        synchronized (LOCK) {
            garantirSessaoIniciada();
            return registrarInterno(nivel, categoria, modulo, acao, detalhes, sucesso);
        }
    }

    public static EventoLog registrar(NivelLog nivel, CategoriaLog categoria, String modulo,
                                      String acao, Map<String, String> detalhes, boolean sucesso) {
        synchronized (LOCK) {
            garantirSessaoIniciada();
            NivelLog n = nivel != null ? nivel : NivelLog.INFO;
            CategoriaLog cat = categoria != null ? categoria : CategoriaLog.SISTEMA;
            sequencialEventoSessao++;
            EventoLog evento = new EventoLog(
                    sequencialEventoSessao,
                    LocalDateTime.now(),
                    n,
                    cat,
                    modulo,
                    operadorAtual,
                    acao,
                    detalhes,
                    sucesso
            );
            processarEvento(evento);
            return evento;
        }
    }

    // ==================== ATALHOS SEMANTICOS ====================

    public static EventoLog info(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.INFO, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog sucesso(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.SUCESSO, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog alerta(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.ALERTA, categoria, modulo, acao, detalhes, false);
    }

    public static EventoLog erro(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.ERRO, categoria, modulo, acao, detalhes, false);
    }

    public static EventoLog seguranca(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.SEGURANCA, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog seguranca(CategoriaLog categoria, String modulo, String acao, String detalhes, boolean sucesso) {
        return registrar(NivelLog.SEGURANCA, categoria, modulo, acao, detalhes, sucesso);
    }

    public static EventoLog operacao(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.OPERACAO, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog api(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.API, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog api(CategoriaLog categoria, String modulo, String acao, String detalhes, boolean sucesso) {
        return registrar(NivelLog.API, categoria, modulo, acao, detalhes, sucesso);
    }

    public static EventoLog planilha(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.PLANILHA, categoria, modulo, acao, detalhes, true);
    }

    public static EventoLog dashboard(CategoriaLog categoria, String modulo, String acao, String detalhes) {
        return registrar(NivelLog.DASHBOARD, categoria, modulo, acao, detalhes, true);
    }

    // ==================== PROCESSAMENTO INTERNO ====================

    private static void garantirSessaoIniciada() {
        if (!sessaoAtiva) {
            iniciarSessao("Execução Automática");
        }
    }

    private static EventoLog registrarInterno(NivelLog nivel, CategoriaLog categoria, String modulo,
                                              String acao, String detalhes, boolean sucesso) {
        NivelLog n = nivel != null ? nivel : NivelLog.INFO;
        CategoriaLog cat = categoria != null ? categoria : CategoriaLog.SISTEMA;
        sequencialEventoSessao++;
        EventoLog evento = new EventoLog(
                sequencialEventoSessao,
                LocalDateTime.now(),
                n,
                cat,
                modulo,
                operadorAtual,
                acao,
                detalhes,
                sucesso
        );
        processarEvento(evento);
        return evento;
    }

    private static void processarEvento(EventoLog evento) {
        eventosSessaoAtual.add(evento);
        contadoresSessaoAtual.merge(evento.getNivel(), 1L, Long::sum);
        operadoresSessaoAtual.add(evento.getOperador());
        if (!"SISTEMA".equalsIgnoreCase(evento.getOperador())) {
            ultimoOperadorRegistrado = evento.getOperador();
        }
        if (ehBloqueioSegurancaOuMargem(evento)) {
            bloqueiosSessaoAtual++;
        }

        imprimirNoTerminal(evento);
        persistirLogMarkdown();
    }

    private static boolean ehBloqueioSegurancaOuMargem(EventoLog evento) {
        if (!evento.isSucesso() && (evento.getNivel() == NivelLog.SEGURANCA || evento.getNivel() == NivelLog.ALERTA)) {
            String texto = (evento.getAcao() + " " + evento.getDetalhes()).toLowerCase(Locale.ROOT);
            return texto.contains("bloque")
                    || texto.contains("recusad")
                    || texto.contains("90%")
                    || texto.contains("inválid")
                    || texto.contains("travada")
                    || texto.contains("proibida");
        }
        return false;
    }

    // ==================== SAIDA COLORIDA NO TERMINAL ====================

    private static void imprimirBannerInicio() {
        if (!ConfiguracaoLog.isSaidaTerminalAtiva()) {
            return;
        }
        boolean cores = ConfiguracaoLog.isCoresAnsiAtivas();
        String cBorda = cores ? NivelLog.ANSI_CYAN_BOLD : "";
        String cTitulo = cores ? NivelLog.ANSI_WHITE_BOLD : "";
        String cDim = cores ? NivelLog.ANSI_GRAY : "";
        String reset = cores ? NivelLog.ANSI_RESET : "";

        System.out.println();
        System.out.println(cBorda + "╭──────────────────────────────────────────────────────────────────────────────────────────╮" + reset);
        System.out.println(cBorda + "│ " + cTitulo + "📋 PSC PORTO — SISTEMA DE LOGS OPERACIONAIS"
                + cDim + String.format("  |  Sessão #%d  |  %s", numeroSessaoAtual, inicioSessaoAtual.format(FORMATO_DATA_HORA))
                + reset);
        System.out.println(cBorda + "│ " + cDim + "Origem : " + reset + origemSessaoAtual);
        System.out.println(cBorda + "│ " + cDim + "Arquivo: " + reset + ConfiguracaoLog.getCaminhoArquivoLog());
        System.out.println(cBorda + "╰──────────────────────────────────────────────────────────────────────────────────────────╯" + reset);
    }

    private static void imprimirBannerFim(String duracao) {
        if (!ConfiguracaoLog.isSaidaTerminalAtiva()) {
            return;
        }
        boolean cores = ConfiguracaoLog.isCoresAnsiAtivas();
        String cBorda = cores ? NivelLog.ANSI_CYAN_BOLD : "";
        String cVerde = cores ? NivelLog.SUCESSO.getCorAnsi() : "";
        String cDim = cores ? NivelLog.ANSI_GRAY : "";
        String reset = cores ? NivelLog.ANSI_RESET : "";

        System.out.println(cBorda + "╭──────────────────────────────────────────────────────────────────────────────────────────╮" + reset);
        System.out.println(cBorda + "│ " + cVerde + "✅ SESSÃO #" + numeroSessaoAtual + " FINALIZADA"
                + reset + cDim + String.format("  |  Duração: %s  |  Eventos: %d  |  Bloqueios: %d",
                duracao, eventosSessaoAtual.size(), bloqueiosSessaoAtual) + reset);
        System.out.println(cBorda + "│ " + cDim + "Log salvo em: " + reset + ConfiguracaoLog.getCaminhoArquivoLog());
        System.out.println(cBorda + "╰──────────────────────────────────────────────────────────────────────────────────────────╯" + reset);
        System.out.println();
    }

    private static void imprimirNoTerminal(EventoLog evento) {
        if (!ConfiguracaoLog.isSaidaTerminalAtiva()) {
            return;
        }
        boolean cores = ConfiguracaoLog.isCoresAnsiAtivas();
        String reset = cores ? NivelLog.ANSI_RESET : "";
        String dim = cores ? NivelLog.ANSI_GRAY : "";
        String bold = cores ? NivelLog.ANSI_BOLD : "";
        String corCategoria = cores ? "\u001B[36m" : "";
        String corOperador = cores ? "\u001B[33m" : "";

        String hora = dim + "[" + evento.getHoraFormatada() + "]" + reset;
        String nivel = evento.getNivel().formatarTerminal(cores);
        String categoria = corCategoria + "[" + evento.getCategoria().formatarTerminal() + "]" + reset;
        String operador = corOperador + "[" + String.format("%-10s", truncar(evento.getOperador(), 10)) + "]" + reset;
        String acao = bold + evento.getAcao() + reset;
        String detalhes = evento.getDetalhes().isBlank() ? "" : dim + " — " + reset + evento.getDetalhes();

        System.out.println(hora + " " + nivel + " " + categoria + " " + operador + " " + acao + detalhes);
    }

    // ==================== PERSISTENCIA EM LOG.MD ====================

    private static void carregarHistoricoExistente() {
        sessoesAnteriores = 0;
        eventosAnteriores = 0;
        historicoSessoesAnteriores = "";
        for (NivelLog n : NivelLog.values()) {
            contadoresAnteriores.put(n, 0L);
        }

        Path caminho = ConfiguracaoLog.getCaminhoArquivoLog();
        if (!Files.exists(caminho)) {
            return;
        }

        try {
            String conteudo = Files.readString(caminho, StandardCharsets.UTF_8);
            if (conteudo == null || conteudo.isBlank()) {
                return;
            }

            // 1. Extrai metadados acumulados anteriores
            Matcher metaMatcher = PADRAO_META.matcher(conteudo);
            if (metaMatcher.find()) {
                String corpoMeta = metaMatcher.group(1);
                Matcher par = PADRAO_PAR_META.matcher(corpoMeta);
                while (par.find()) {
                    String chave = par.group(1);
                    long valor = Long.parseLong(par.group(2));
                    switch (chave) {
                        case "sessoes" -> sessoesAnteriores = (int) valor;
                        case "eventos" -> eventosAnteriores = valor;
                        default -> {
                            try {
                                NivelLog nivel = NivelLog.valueOf(chave);
                                contadoresAnteriores.put(nivel, valor);
                            } catch (IllegalArgumentException ignored) {
                                // ignora campos desconhecidos
                            }
                        }
                    }
                }
            }

            // 2. Extrai bloco preservado das sessoes anteriores
            int idxInicio = conteudo.indexOf(MARCADOR_HISTORICO_INICIO);
            int idxFim = conteudo.indexOf(MARCADOR_HISTORICO_FIM);
            if (idxInicio >= 0 && idxFim > idxInicio) {
                String bloco = conteudo.substring(idxInicio + MARCADOR_HISTORICO_INICIO.length(), idxFim).trim();
                historicoSessoesAnteriores = bloco;
            }

            // 3. Fallback caso exista sessao sem metadado
            if (sessoesAnteriores == 0 && !historicoSessoesAnteriores.isBlank()) {
                Matcher mSessao = PADRAO_SESSAO_TITULO.matcher(historicoSessoesAnteriores);
                int maxNum = 0;
                while (mSessao.find()) {
                    maxNum = Math.max(maxNum, Integer.parseInt(mSessao.group(1)));
                }
                sessoesAnteriores = maxNum;
            }
        } catch (Exception e) {
            System.err.println("[LoggerPorto] Aviso: nao foi possivel ler historico anterior de log.md: " + e.getMessage());
        }
    }

    private static void persistirLogMarkdown() {
        Path caminho = ConfiguracaoLog.getCaminhoArquivoLog();
        try {
            Path pai = caminho.getParent();
            if (pai != null && !Files.exists(pai)) {
                Files.createDirectories(pai);
            }

            String markdown = construirDocumentoMarkdown();
            Files.writeString(
                    caminho,
                    markdown,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );
        } catch (IOException e) {
            System.err.println("[LoggerPorto] Erro ao gravar " + caminho + ": " + e.getMessage());
        }
    }

    private static String construirDocumentoMarkdown() {
        int totalSessoes = sessoesAnteriores + 1;
        long totalEventos = eventosAnteriores + eventosSessaoAtual.size();
        LocalDateTime agora = fimSessaoAtual != null ? fimSessaoAtual : LocalDateTime.now();

        EnumMap<NivelLog, Long> totais = new EnumMap<>(NivelLog.class);
        for (NivelLog n : NivelLog.values()) {
            totais.put(n, contadoresAnteriores.getOrDefault(n, 0L) + contadoresSessaoAtual.getOrDefault(n, 0L));
        }

        StringBuilder sb = new StringBuilder(8192);

        // Metadados invisiveis para preservacao exata de contadores entre execucoes
        sb.append("<!-- PSC-META sessoes=").append(totalSessoes)
                .append(" eventos=").append(totalEventos);
        for (NivelLog n : NivelLog.values()) {
            sb.append(" ").append(n.name()).append("=").append(totais.get(n));
        }
        sb.append(" -->\n\n");

        // Cabecalho principal
        sb.append("# 📋 PSC Porto — Log Operacional do Sistema\n\n");
        sb.append("> Registro cronológico automático de todas as operações do **PSC — Sistema de Gestão de Pátio Portuário** ")
                .append("(autenticação, segurança AES-256-GCM, regra dos 90%, estiva, transbordo, despacho, personalização, ")
                .append("APIs de cotação, dashboard e persistência `.xlsx`).\n\n");

        // Painel de Resumo Geral
        sb.append("## 📊 Painel de Resumo Geral\n\n");
        sb.append("| Indicador | Valor |\n");
        sb.append("| :--- | :--- |\n");
        sb.append("| **Total de Sessões** | `").append(totalSessoes).append("` |\n");
        sb.append("| **Total de Eventos Registrados** | `").append(totalEventos).append("` |\n");
        sb.append("| **Última Atualização** | `").append(agora.format(FORMATO_DATA_HORA)).append("` |\n");
        sb.append("| **Último Operador Ativo** | `").append(escaparCelula(ultimoOperadorRegistrado)).append("` |\n");
        sb.append("| **Sessão Mais Recente** | `#").append(numeroSessaoAtual).append(" — ")
                .append(escaparCelula(origemSessaoAtual))
                .append(sessaoFinalizada ? " (✅ Finalizada)` |\n\n" : " (🟢 Em andamento)` |\n\n");

        // Tabela de Contadores por Nivel
        sb.append("### 📈 Contadores por Nível\n\n");
        sb.append("| ✅ Sucessos | 🚢 Operações | 📊 Planilha | 🔒 Segurança | ⚠️ Alertas / Bloqueios | 🌐 API | 📈 Dashboard | ℹ️ Info | ❌ Erros |\n");
        sb.append("| :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |\n");
        sb.append("| **").append(totais.get(NivelLog.SUCESSO))
                .append("** | **").append(totais.get(NivelLog.OPERACAO))
                .append("** | **").append(totais.get(NivelLog.PLANILHA))
                .append("** | **").append(totais.get(NivelLog.SEGURANCA))
                .append("** | **").append(totais.get(NivelLog.ALERTA))
                .append("** | **").append(totais.get(NivelLog.API))
                .append("** | **").append(totais.get(NivelLog.DASHBOARD))
                .append("** | **").append(totais.get(NivelLog.INFO))
                .append("** | **").append(totais.get(NivelLog.ERRO))
                .append("** |\n\n");

        sb.append("---\n\n");

        // Bloco de historico (sessao atual no topo + sessoes anteriores preservadas abaixo)
        sb.append(MARCADOR_HISTORICO_INICIO).append("\n\n");
        sb.append(construirBlocoSessaoAtual());

        if (!historicoSessoesAnteriores.isBlank()) {
            sb.append("\n---\n\n");
            sb.append(historicoSessoesAnteriores).append("\n");
        }
        sb.append("\n").append(MARCADOR_HISTORICO_FIM).append("\n");

        return sb.toString();
    }

    private static String construirBlocoSessaoAtual() {
        StringBuilder sb = new StringBuilder(4096);
        LocalDateTime referenciaFim = fimSessaoAtual != null ? fimSessaoAtual : LocalDateTime.now();
        String duracao = formatarDuracao(inicioSessaoAtual, referenciaFim);
        String status = sessaoFinalizada ? "✅ Finalizada" : "🟢 Em andamento";

        sb.append("## 🚀 Sessão #").append(numeroSessaoAtual)
                .append(" — ").append(inicioSessaoAtual.format(FORMATO_DATA_HORA))
                .append(" (").append(escaparCelula(origemSessaoAtual)).append(")\n\n");

        sb.append("> **Status:** ").append(status)
                .append(" · **Início:** `").append(inicioSessaoAtual.format(FORMATO_DATA_HORA)).append("`");
        if (fimSessaoAtual != null) {
            sb.append(" · **Fim:** `").append(fimSessaoAtual.format(FORMATO_DATA_HORA)).append("`");
        }
        sb.append(" · **Duração:** `").append(duracao).append("`")
                .append(" · **Eventos:** `").append(eventosSessaoAtual.size()).append("`")
                .append(" · **Bloqueios (Segurança/90%):** `").append(bloqueiosSessaoAtual).append("`\n\n");

        // Tabela cronologica completa
        sb.append("| # | Hora | Nível | Categoria | Módulo | Operador | Ação | Detalhes |\n");
        sb.append("| :---: | :---: | :--- | :--- | :--- | :--- | :--- | :--- |\n");

        for (EventoLog ev : eventosSessaoAtual) {
            sb.append("| ").append(ev.getIdSequencial())
                    .append(" | `").append(ev.getHoraFormatada()).append("`")
                    .append(" | ").append(ev.getNivel().getSeloMarkdown())
                    .append(" | ").append(escaparCelula(ev.getCategoria().getRotulo()))
                    .append(" | `").append(escaparCelula(ev.getModulo())).append("`")
                    .append(" | `").append(escaparCelula(ev.getOperador())).append("`")
                    .append(" | **").append(escaparCelula(ev.getAcao())).append("**")
                    .append(" | ").append(ev.getDetalhes().isBlank() ? "—" : escaparCelula(ev.getDetalhes()))
                    .append(" |\n");
        }

        // Mini resumo da sessao
        sb.append("\n### 📌 Resumo da Sessão #").append(numeroSessaoAtual).append("\n\n");
        sb.append("- **Origem:** ").append(escaparCelula(origemSessaoAtual)).append("\n");
        sb.append("- **Duração:** `").append(duracao).append("` · **Total de eventos:** `")
                .append(eventosSessaoAtual.size()).append("`\n");
        sb.append("- **Bloqueios de Segurança / Regra 90% detectados:** `").append(bloqueiosSessaoAtual).append("`\n");
        sb.append("- **Operadores participantes:** `")
                .append(String.join("`, `", operadoresSessaoAtual)).append("`\n");
        sb.append("- **Distribuição na sessão:** ")
                .append("✅ ").append(contadoresSessaoAtual.get(NivelLog.SUCESSO))
                .append(" · 🚢 ").append(contadoresSessaoAtual.get(NivelLog.OPERACAO))
                .append(" · 📊 ").append(contadoresSessaoAtual.get(NivelLog.PLANILHA))
                .append(" · 🔒 ").append(contadoresSessaoAtual.get(NivelLog.SEGURANCA))
                .append(" · ⚠️ ").append(contadoresSessaoAtual.get(NivelLog.ALERTA))
                .append(" · 🌐 ").append(contadoresSessaoAtual.get(NivelLog.API))
                .append(" · 📈 ").append(contadoresSessaoAtual.get(NivelLog.DASHBOARD))
                .append(" · ℹ️ ").append(contadoresSessaoAtual.get(NivelLog.INFO))
                .append(" · ❌ ").append(contadoresSessaoAtual.get(NivelLog.ERRO))
                .append("\n");

        return sb.toString();
    }

    private static String formatarDuracao(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null || fim == null) {
            return "0,00s";
        }
        long ms = Math.max(0, Duration.between(inicio, fim).toMillis());
        if (ms < 1000) {
            return ms + " ms";
        }
        double segundos = ms / 1000.0;
        if (segundos < 60) {
            return String.format(Locale.forLanguageTag("pt-BR"), "%.2fs", segundos);
        }
        long minutos = ms / 60000;
        double restoSeg = (ms % 60000) / 1000.0;
        return String.format(Locale.forLanguageTag("pt-BR"), "%dmin %.1fs", minutos, restoSeg);
    }

    private static String escaparCelula(String texto) {
        if (texto == null) {
            return "";
        }
        return texto
                .replace("\r\n", " ")
                .replace("\n", " ")
                .replace("\r", " ")
                .replace("|", "\\|")
                .trim();
    }

    private static String truncar(String texto, int max) {
        if (texto == null) {
            return "";
        }
        if (texto.length() <= max) {
            return texto;
        }
        return texto.substring(0, Math.max(1, max - 1)) + "…";
    }
}
