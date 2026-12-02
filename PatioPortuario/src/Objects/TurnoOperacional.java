package Objects;

/**
 * Entidade que representa um turno operacional de pátio/terminal portuário.
 * Persistida na aba "Turnos" de Usuarios.xlsx.
 */
public class TurnoOperacional {
    private static int sequencialId = 0;

    private final String idTurno;
    private String nome;
    private String patioTerminal;
    private String horarioInicio;
    private String horarioFim;
    private boolean ativo;

    public TurnoOperacional(String nome, String patioTerminal, String horarioInicio, String horarioFim) {
        this(gerarProximoId(), nome, patioTerminal, horarioInicio, horarioFim, true);
    }

    public TurnoOperacional(String idTurno, String nome, String patioTerminal,
                            String horarioInicio, String horarioFim, boolean ativo) {
        this.idTurno = (idTurno != null && !idTurno.isBlank()) ? idTurno.trim().toUpperCase() : gerarProximoId();
        this.nome = (nome != null && !nome.isBlank()) ? nome.trim() : "Turno Operacional";
        this.patioTerminal = (patioTerminal != null && !patioTerminal.isBlank())
                ? patioTerminal.trim()
                : "Pátio Principal — Terminal de Exportação";
        this.horarioInicio = horarioInicio != null ? horarioInicio.trim() : "";
        this.horarioFim = horarioFim != null ? horarioFim.trim() : "";
        this.ativo = ativo;
        sincronizarContadorId(this.idTurno);
    }

    public static TurnoOperacional reconstruir(String idTurno, String nome, String patioTerminal,
                                               String horarioInicio, String horarioFim, boolean ativo) {
        if (idTurno == null || idTurno.isBlank()) {
            return new TurnoOperacional(gerarProximoId(), nome, patioTerminal, horarioInicio, horarioFim, ativo);
        }
        return new TurnoOperacional(idTurno.trim(), nome, patioTerminal, horarioInicio, horarioFim, ativo);
    }

    private static synchronized String gerarProximoId() {
        ++sequencialId;
        return "TRN-" + sequencialId;
    }

    private static synchronized void sincronizarContadorId(String idTurno) {
        if (idTurno != null && idTurno.toUpperCase().startsWith("TRN-")) {
            String sufixo = idTurno.substring(4).trim();
            try {
                int num = Integer.parseInt(sufixo);
                if (num > sequencialId) {
                    sequencialId = num;
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public String getIdTurno() {
        return idTurno;
    }

    public String getNome() {
        return nome;
    }

    public boolean setNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return false;
        }
        this.nome = nome.trim();
        return true;
    }

    public String getPatioTerminal() {
        return patioTerminal;
    }

    public boolean setPatioTerminal(String patioTerminal) {
        if (patioTerminal == null || patioTerminal.isBlank()) {
            return false;
        }
        this.patioTerminal = patioTerminal.trim();
        return true;
    }

    public String getHorarioInicio() {
        return horarioInicio;
    }

    public boolean setHorarioInicio(String horarioInicio) {
        if (horarioInicio == null || horarioInicio.isBlank()) {
            return false;
        }
        this.horarioInicio = horarioInicio.trim();
        return true;
    }

    public String getHorarioFim() {
        return horarioFim;
    }

    public boolean setHorarioFim(String horarioFim) {
        if (horarioFim == null || horarioFim.isBlank()) {
            return false;
        }
        this.horarioFim = horarioFim.trim();
        return true;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public String getDescricaoCompleta() {
        if (!horarioInicio.isBlank() && !horarioFim.isBlank()) {
            return String.format("%s (%s · %s–%s)", patioTerminal, nome, horarioInicio, horarioFim);
        }
        return String.format("%s (%s)", patioTerminal, nome);
    }

    @Override
    public String toString() {
        return String.format("%s · %s", idTurno, getDescricaoCompleta());
    }
}
