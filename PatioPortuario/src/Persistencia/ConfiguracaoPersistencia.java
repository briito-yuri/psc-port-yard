package Persistencia;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuracao central da persistencia em planilhas .xlsx do sistema PSC Porto.
 * Guarda os caminhos dos arquivos e a senha de protecao definida no codigo.
 */
public final class ConfiguracaoPersistencia {

    // Senha interna definida no codigo para travar/destravar e proteger as planilhas .xlsx
    private static final String SENHA_MESTRA_PLANILHA = "PSC#Porto@2026!XlsxLock";

    public static final String ARQUIVO_PATIO = "PatioPortuario.xlsx";
    public static final String ARQUIVO_USUARIOS = "Usuarios.xlsx";

    private ConfiguracaoPersistencia() {
    }

    public static String getSenhaMestraPlanilha() {
        return SENHA_MESTRA_PLANILHA;
    }

    /**
     * Resolve automaticamente a pasta PatioPortuario/dados independente de onde o programa
     * foi executado (raiz do workspace Porto ou dentro de PatioPortuario).
     */
    public static Path getDiretorioDadosPadrao() {
        Path atual = Paths.get("").toAbsolutePath().normalize();
        Path subprojeto = atual.resolve("PatioPortuario");
        if (Files.isDirectory(subprojeto.resolve("src"))) {
            return subprojeto.resolve("dados");
        }
        return atual.resolve("dados");
    }

    public static Path getCaminhoPlanilhaPatio() {
        return getDiretorioDadosPadrao().resolve(ARQUIVO_PATIO);
    }

    public static Path getCaminhoPlanilhaUsuarios() {
        return getDiretorioDadosPadrao().resolve(ARQUIVO_USUARIOS);
    }
}
