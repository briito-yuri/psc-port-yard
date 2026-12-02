package Logs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuracao central do sistema de logs do PSC Porto.
 * Resolve automaticamente o caminho de <raiz>/log.md
 * independente de o programa ser executado a partir da raiz do projeto
 * ou de dentro do subdiretorio PatioPortuario.
 */
public final class ConfiguracaoLog {
    public static final String NOME_ARQUIVO_LOG = "log.md";

    private static volatile Path caminhoLogPersonalizado = null;
    private static volatile boolean coresAnsiAtivas = detectarSuporteCoresPadrao();
    private static volatile boolean saidaTerminalAtiva = true;

    private ConfiguracaoLog() {
    }

    private static boolean detectarSuporteCoresPadrao() {
        String noColor = System.getenv("NO_COLOR");
        return noColor == null || noColor.isBlank();
    }

    public static Path getCaminhoArquivoLog() {
        if (caminhoLogPersonalizado != null) {
            return caminhoLogPersonalizado;
        }
        return resolverCaminhoLogPadrao();
    }

    public static void setCaminhoArquivoLog(Path caminho) {
        caminhoLogPersonalizado = caminho;
    }

    public static void restaurarCaminhoPadrao() {
        caminhoLogPersonalizado = null;
    }

    public static boolean isCoresAnsiAtivas() {
        return coresAnsiAtivas;
    }

    public static void setCoresAnsiAtivas(boolean ativas) {
        coresAnsiAtivas = ativas;
    }

    public static boolean isSaidaTerminalAtiva() {
        return saidaTerminalAtiva;
    }

    public static void setSaidaTerminalAtiva(boolean ativa) {
        saidaTerminalAtiva = ativa;
    }

    /**
     * Localiza a raiz do projeto (pasta que contem PatioPortuario/src) e retorna <raiz>/log.md.
     */
    public static Path resolverCaminhoLogPadrao() {
        Path atual = Paths.get("").toAbsolutePath().normalize();

        // Caso 1: executado da raiz do projeto
        if (Files.isDirectory(atual.resolve("PatioPortuario").resolve("src"))) {
            return atual.resolve(NOME_ARQUIVO_LOG);
        }

        // Caso 2: executado de dentro de PatioPortuario (ou subpastas)
        Path cursor = atual;
        while (cursor != null) {
            if (Files.isDirectory(cursor.resolve("PatioPortuario").resolve("src"))) {
                return cursor.resolve(NOME_ARQUIVO_LOG);
            }
            if ("PatioPortuario".equals(cursor.getFileName() != null ? cursor.getFileName().toString() : "")
                    && Files.isDirectory(cursor.resolve("src"))
                    && cursor.getParent() != null) {
                return cursor.getParent().resolve(NOME_ARQUIVO_LOG);
            }
            cursor = cursor.getParent();
        }

        // Fallback seguro
        return atual.resolve(NOME_ARQUIVO_LOG);
    }
}
