package Persistencia;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Responsavel pela protecao por senha das planilhas .xlsx:
 * 1) Trava criptografica em disco (AES-256-GCM + PBKDF2WithHmacSHA256) quando o usuario esta deslogado.
 * 2) Hash de protecao nativo do Excel (ISO/IEC 29500) embutido nas abas e na pasta de trabalho do .xlsx.
 */
public final class CriptografiaPlanilha {

    private static final byte[] CABECALHO_MAGICO = "PSCXLSX1".getBytes(StandardCharsets.US_ASCII);
    private static final int TAMANHO_SALT = 16;
    private static final int TAMANHO_IV_GCM = 12;
    private static final int TAMANHO_TAG_GCM_BITS = 128;
    private static final int ITERACOES_PBKDF2 = 100_000;
    private static final int TAMANHO_CHAVE_BITS = 256;

    private static final SecureRandom RANDOM = new SecureRandom();

    private CriptografiaPlanilha() {
    }

    public static boolean estaTravada(byte[] conteudo) {
        if (conteudo == null || conteudo.length < CABECALHO_MAGICO.length) {
            return false;
        }
        for (int i = 0; i < CABECALHO_MAGICO.length; i++) {
            if (conteudo[i] != CABECALHO_MAGICO[i]) {
                return false;
            }
        }
        return true;
    }

    public static boolean estaTravadaNoDisco(Path arquivo) throws IOException {
        if (arquivo == null || !Files.exists(arquivo)) {
            return false;
        }
        byte[] bytes = Files.readAllBytes(arquivo);
        return estaTravada(bytes);
    }

    public static byte[] criptografarBytes(byte[] dadosXlsx, String senha) {
        validarSenha(senha);
        if (dadosXlsx == null) {
            throw new IllegalArgumentException("Conteudo da planilha nao pode ser nulo.");
        }
        if (estaTravada(dadosXlsx)) {
            return dadosXlsx;
        }
        try {
            byte[] salt = new byte[TAMANHO_SALT];
            byte[] iv = new byte[TAMANHO_IV_GCM];
            RANDOM.nextBytes(salt);
            RANDOM.nextBytes(iv);

            SecretKey chave = derivarChave(senha, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, chave, new GCMParameterSpec(TAMANHO_TAG_GCM_BITS, iv));
            byte[] cifrado = cipher.doFinal(dadosXlsx);

            byte[] pacote = new byte[CABECALHO_MAGICO.length + TAMANHO_SALT + TAMANHO_IV_GCM + cifrado.length];
            int pos = 0;
            System.arraycopy(CABECALHO_MAGICO, 0, pacote, pos, CABECALHO_MAGICO.length);
            pos += CABECALHO_MAGICO.length;
            System.arraycopy(salt, 0, pacote, pos, TAMANHO_SALT);
            pos += TAMANHO_SALT;
            System.arraycopy(iv, 0, pacote, pos, TAMANHO_IV_GCM);
            pos += TAMANHO_IV_GCM;
            System.arraycopy(cifrado, 0, pacote, pos, cifrado.length);
            return pacote;
        } catch (GeneralSecurityException e) {
            throw new SecurityException("Falha ao criptografar planilha .xlsx.", e);
        }
    }

    public static byte[] descriptografarBytes(byte[] dadosTravados, String senha) {
        validarSenha(senha);
        if (dadosTravados == null) {
            throw new IllegalArgumentException("Conteudo da planilha nao pode ser nulo.");
        }
        if (!estaTravada(dadosTravados)) {
            return dadosTravados;
        }
        int minimo = CABECALHO_MAGICO.length + TAMANHO_SALT + TAMANHO_IV_GCM + 16;
        if (dadosTravados.length < minimo) {
            throw new SecurityException("Arquivo .xlsx travado corrompido ou incompleto.");
        }
        try {
            int pos = CABECALHO_MAGICO.length;
            byte[] salt = Arrays.copyOfRange(dadosTravados, pos, pos + TAMANHO_SALT);
            pos += TAMANHO_SALT;
            byte[] iv = Arrays.copyOfRange(dadosTravados, pos, pos + TAMANHO_IV_GCM);
            pos += TAMANHO_IV_GCM;
            byte[] cifrado = Arrays.copyOfRange(dadosTravados, pos, dadosTravados.length);

            SecretKey chave = derivarChave(senha, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, chave, new GCMParameterSpec(TAMANHO_TAG_GCM_BITS, iv));
            return cipher.doFinal(cifrado);
        } catch (GeneralSecurityException e) {
            throw new SecurityException("Senha invalida ou arquivo .xlsx adulterado.", e);
        }
    }

    public static void travarArquivo(Path arquivo, String senha) throws IOException {
        if (arquivo == null || !Files.exists(arquivo)) {
            return;
        }
        liberarPermissaoEscrita(arquivo);
        byte[] conteudoAtual = Files.readAllBytes(arquivo);
        if (!estaTravada(conteudoAtual)) {
            byte[] cifrado = criptografarBytes(conteudoAtual, senha);
            Files.write(arquivo, cifrado);
        }
        aplicarSomenteLeitura(arquivo);
    }

    public static void destravarArquivo(Path arquivo, String senha) throws IOException {
        if (arquivo == null || !Files.exists(arquivo)) {
            return;
        }
        liberarPermissaoEscrita(arquivo);
        byte[] conteudoAtual = Files.readAllBytes(arquivo);
        if (estaTravada(conteudoAtual)) {
            byte[] aberto = descriptografarBytes(conteudoAtual, senha);
            Files.write(arquivo, aberto);
        }
    }

    public static void gravarArquivoTravado(Path arquivo, byte[] dadosXlsxAbertos, String senha) throws IOException {
        Path pai = arquivo.getParent();
        if (pai != null && !Files.exists(pai)) {
            Files.createDirectories(pai);
        }
        liberarPermissaoEscrita(arquivo);
        byte[] cifrado = criptografarBytes(dadosXlsxAbertos, senha);
        Files.write(arquivo, cifrado);
        aplicarSomenteLeitura(arquivo);
    }

    public static byte[] lerArquivoTravadoEmMemoria(Path arquivo, String senha) throws IOException {
        byte[] brutos = Files.readAllBytes(arquivo);
        return estaTravada(brutos) ? descriptografarBytes(brutos, senha) : brutos;
    }

    /**
     * Gera o hash de 16 bits no formato padrao OOXML do Excel para atributos
     * sheetProtection/@password e workbookProtection/@workbookPassword.
     */
    public static String gerarHashProtecaoExcel(String senha) {
        if (senha == null || senha.isEmpty()) {
            return "";
        }
        byte[] bytes = senha.getBytes(StandardCharsets.ISO_8859_1);
        int hash = 0;
        for (int i = bytes.length - 1; i >= 0; i--) {
            hash = ((hash >> 14) & 0x01) | ((hash << 1) & 0x7FFF);
            hash ^= (bytes[i] & 0xFF);
        }
        hash = ((hash >> 14) & 0x01) | ((hash << 1) & 0x7FFF);
        hash ^= bytes.length;
        hash ^= 0xCE4B;
        return String.format("%04X", hash & 0xFFFF);
    }

    private static SecretKey derivarChave(String senha, byte[] salt) throws GeneralSecurityException {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(senha.toCharArray(), salt, ITERACOES_PBKDF2, TAMANHO_CHAVE_BITS);
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(keyBytes, "AES");
    }

    private static void validarSenha(String senha) {
        if (senha == null || senha.isBlank()) {
            throw new IllegalArgumentException("A senha de protecao da planilha nao pode estar vazia.");
        }
    }

    private static void liberarPermissaoEscrita(Path arquivo) {
        if (Files.exists(arquivo)) {
            arquivo.toFile().setWritable(true);
        }
    }

    private static void aplicarSomenteLeitura(Path arquivo) {
        if (Files.exists(arquivo)) {
            arquivo.toFile().setReadOnly();
        }
    }
}
