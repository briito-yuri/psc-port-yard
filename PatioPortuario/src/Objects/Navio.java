package Objects;

import java.util.ArrayList;
import java.util.List;

public class Navio {
    private static int idNumberNavio = 0;

    // Paleta naval escura oficial do projeto PSC Porto V9 (sem rosa!)
    public static final List<String> PALETA_NAVAL_OFICIAL = List.of(
            "#1E3A5F", // Azul Naval
            "#1E4D45", // Verde Naval
            "#334155", // Grafite Naval
            "#7C2D2B", // Óxido Naval
            "#20252E", // Antracito
            "#6E4A26"  // Ocre Naval
    );

    private final int numeroSequencial;
    private final String idNavio;
    private String nome;
    private final double capacidadeTransporte;
    private String corCascoHex;
    private String corChamineHex;
    private String berco;
    private boolean idVerticalPopa;
    private ArrayList<Carga> poraoNavio = new ArrayList<>();

    public Navio(String nome, double capacidadeTransporte) {
        this(nome, capacidadeTransporte, null, null);
    }

    public Navio(String nome, double capacidadeTransporte, String corCascoHex, String berco) {
        ++idNumberNavio;
        this.numeroSequencial = idNumberNavio;
        this.idNavio = "NAV-" + idNumberNavio;
        this.nome = nome;
        this.capacidadeTransporte = capacidadeTransporte;
        this.corCascoHex = isCorCascoPermitida(corCascoHex)
                ? corCascoHex.toUpperCase()
                : PALETA_NAVAL_OFICIAL.get((idNumberNavio - 1) % PALETA_NAVAL_OFICIAL.size());
        this.corChamineHex = definirCorChaminePadrao(this.corCascoHex);
        this.berco = (berco != null && !berco.isBlank())
                ? berco.trim()
                : String.format("Berço %02d", idNumberNavio);
        this.idVerticalPopa = true;
    }

    private Navio(String idNavio, int numeroSequencial, String nome, double capacidadeTransporte,
                  String corCascoHex, String corChamineHex, String berco, boolean idVerticalPopa) {
        this.numeroSequencial = numeroSequencial;
        this.idNavio = idNavio;
        this.nome = nome;
        this.capacidadeTransporte = capacidadeTransporte;
        this.corCascoHex = isCorCascoPermitida(corCascoHex)
                ? corCascoHex.toUpperCase()
                : PALETA_NAVAL_OFICIAL.get(Math.max(0, numeroSequencial - 1) % PALETA_NAVAL_OFICIAL.size());
        this.corChamineHex = (corChamineHex != null && corChamineHex.matches("^#[0-9A-Fa-f]{6}$"))
                ? corChamineHex.toUpperCase()
                : definirCorChaminePadrao(this.corCascoHex);
        this.berco = (berco != null && !berco.isBlank())
                ? berco.trim()
                : String.format("Berço %02d", Math.max(1, numeroSequencial));
        this.idVerticalPopa = idVerticalPopa;
        if (numeroSequencial > idNumberNavio) {
            idNumberNavio = numeroSequencial;
        }
    }

    public static Navio reconstruir(String idNavio, int numeroSequencial, String nome, double capacidadeTransporte,
                                    String corCascoHex, String corChamineHex, String berco, boolean idVerticalPopa) {
        int seq = numeroSequencial;
        if (seq <= 0 && idNavio != null && idNavio.startsWith("NAV-")) {
            try {
                seq = Integer.parseInt(idNavio.substring(4).trim());
            } catch (NumberFormatException ignored) {
                seq = ++idNumberNavio;
            }
        }
        String idFinal = (idNavio != null && !idNavio.isBlank()) ? idNavio.trim() : ("NAV-" + seq);
        return new Navio(idFinal, seq, nome, capacidadeTransporte, corCascoHex, corChamineHex, berco, idVerticalPopa);
    }

    public static boolean isCorCascoPermitida(String corHex) {
        return corHex != null && PALETA_NAVAL_OFICIAL.contains(corHex.toUpperCase());
    }

    private static String definirCorChaminePadrao(String corCascoHex) {
        return switch (corCascoHex.toUpperCase()) {
            case "#1E3A5F" -> "#3B82F6";
            case "#1E4D45" -> "#2EA88F";
            case "#334155" -> "#94A3B8";
            case "#7C2D2B" -> "#D96662";
            case "#20252E" -> "#CBD5E1";
            case "#6E4A26" -> "#D99B52";
            default -> "#3B82F6";
        };
    }

    public int getNumeroSequencial() {
        return numeroSequencial;
    }

    public String getIdNavio() {
        return idNavio;
    }

    public String getNome() {
        return nome;
    }

    public boolean setNome(String novoNome) {
        if (novoNome == null || novoNome.isBlank()) {
            return false;
        }
        this.nome = novoNome.trim();
        return true;
    }

    public double getCapacidadeTransporte() {
        return capacidadeTransporte;
    }

    public String getCorCascoHex() {
        return corCascoHex;
    }

    public boolean setCorCascoHex(String novaCorCascoHex) {
        if (!isCorCascoPermitida(novaCorCascoHex)) {
            return false;
        }
        this.corCascoHex = novaCorCascoHex.toUpperCase();
        return true;
    }

    public String getCorChamineHex() {
        return corChamineHex;
    }

    public boolean setCorChamineHex(String novaCorChamineHex) {
        if (novaCorChamineHex == null || !novaCorChamineHex.matches("^#[0-9A-Fa-f]{6}$")) {
            return false;
        }
        this.corChamineHex = novaCorChamineHex.toUpperCase();
        return true;
    }

    public String getBerco() {
        return berco;
    }

    public boolean setBerco(String novoBerco) {
        if (novoBerco == null || novoBerco.isBlank()) {
            return false;
        }
        this.berco = novoBerco.trim();
        return true;
    }

    public boolean isIdVerticalPopa() {
        return idVerticalPopa;
    }

    public void setIdVerticalPopa(boolean idVerticalPopa) {
        this.idVerticalPopa = idVerticalPopa;
    }

    public boolean personalizar(String novoNome, String novaCorCascoHex, String novaCorChamineHex, Boolean idVerticalPopa) {
        boolean alterado = false;
        if (novoNome != null && setNome(novoNome)) {
            alterado = true;
        }
        if (novaCorCascoHex != null && setCorCascoHex(novaCorCascoHex)) {
            alterado = true;
        }
        if (novaCorChamineHex != null && setCorChamineHex(novaCorChamineHex)) {
            alterado = true;
        }
        if (idVerticalPopa != null) {
            this.idVerticalPopa = idVerticalPopa;
            alterado = true;
        }
        return alterado;
    }

    public ArrayList<Carga> getCargasNavio() {
        return new ArrayList<>(poraoNavio);
    }

    public double pesoAtualNavio() {
        double peso = 0;
        for (Carga carga : poraoNavio) {
            peso += carga.getPesoCarga();
        }
        return peso;
    }

    public double percentualOcupacaoMargem(double margemSegura) {
        double limite = capacidadeTransporte * margemSegura;
        if (limite <= 0) {
            return 0;
        }
        return (pesoAtualNavio() / limite) * 100.0;
    }

    public boolean adicionarCargaNavio(Carga carga) {
        if (carga == null || this.poraoNavio.contains(carga)) {
            return false;
        }
        return this.poraoNavio.add(carga);
    }

    public boolean removerCargaNavio(Carga carga) {
        if (carga == null) {
            return false;
        }
        return this.poraoNavio.remove(carga);
    }

    // busca uma carga especifica dentro do porao do navio pelo id
    public Carga buscarCargaNavio(String idCarga) {
        if (idCarga == null) {
            return null;
        }
        for (Carga carga : poraoNavio) {
            if (carga.getIdCarga().equals(idCarga)) {
                return carga;
            }
        }
        return null;
    }

    // verifica se existe alguma carga perigosa embarcada no navio
    public boolean possuiCargaPerigosa() {
        for (Carga carga : poraoNavio) {
            if (carga.isPerigosa()) {
                return true;
            }
        }
        return false;
    }

    public int quantidadeCargasNavio() {
        return poraoNavio.size();
    }

    @Override
    public String toString() {
        return String.format("%s - %s [%s | %s] (%.2f / %.2f t)",
                idNavio, nome, berco, corCascoHex, pesoAtualNavio(), capacidadeTransporte);
    }
}
