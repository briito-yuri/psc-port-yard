package Logs;

/**
 * Niveis visuais de log do sistema PSC Porto.
 * Cada nivel possui cor ANSI para exibicao no terminal, icone, rotulo curto
 * alinhado para o terminal e selo formatado para o arquivo log.md.
 */
public enum NivelLog {
    INFO("INFO", "ℹ️", "ℹ️ INFO", "\u001B[36m", true),
    SUCESSO("SUCESSO", "✅", "✅ SUCESSO", "\u001B[1;32m", true),
    ALERTA("ALERTA", "⚠️", "⚠️ ALERTA", "\u001B[1;33m", false),
    ERRO("ERRO", "❌", "❌ ERRO", "\u001B[1;31m", false),
    SEGURANCA("SEGURANÇA", "🔒", "🔒 SEGURANÇA", "\u001B[1;35m", true),
    OPERACAO("OPERAÇÃO", "🚢", "🚢 OPERAÇÃO", "\u001B[1;34m", true),
    API("API", "🌐", "🌐 API", "\u001B[96m", true),
    PLANILHA("PLANILHA", "📊", "📊 PLANILHA", "\u001B[32m", true),
    DASHBOARD("DASHBOARD", "📈", "📈 DASHBOARD", "\u001B[94m", true);

    public static final String ANSI_RESET = "\u001B[0m";
    public static final String ANSI_DIM = "\u001B[2m";
    public static final String ANSI_BOLD = "\u001B[1m";
    public static final String ANSI_CYAN_BOLD = "\u001B[1;36m";
    public static final String ANSI_WHITE_BOLD = "\u001B[1;37m";
    public static final String ANSI_GRAY = "\u001B[90m";

    private final String rotulo;
    private final String icone;
    private final String seloMarkdown;
    private final String corAnsi;
    private final boolean sucessoPadrao;

    NivelLog(String rotulo, String icone, String seloMarkdown, String corAnsi, boolean sucessoPadrao) {
        this.rotulo = rotulo;
        this.icone = icone;
        this.seloMarkdown = seloMarkdown;
        this.corAnsi = corAnsi;
        this.sucessoPadrao = sucessoPadrao;
    }

    public String getRotulo() {
        return rotulo;
    }

    public String getIcone() {
        return icone;
    }

    public String getSeloMarkdown() {
        return seloMarkdown;
    }

    public String getCorAnsi() {
        return corAnsi;
    }

    public boolean isSucessoPadrao() {
        return sucessoPadrao;
    }

    public String formatarTerminal(boolean usarCores) {
        String textoAlinhado = String.format("%-9s", rotulo);
        if (!usarCores) {
            return "[" + textoAlinhado + "]";
        }
        return corAnsi + "[" + textoAlinhado + "]" + ANSI_RESET;
    }
}
