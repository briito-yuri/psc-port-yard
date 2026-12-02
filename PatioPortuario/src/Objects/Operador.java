package Objects;

public class Operador {
    private final String matricula;
    private String email;
    private String nome;
    private String senha;
    private String patioTurno;
    private String perfil;
    private boolean ativo;

    public Operador(String matricula, String email, String nome, String senha, String patioTurno) {
        this(matricula, email, nome, senha, patioTurno, "OPERADOR", true);
    }

    public Operador(String matricula, String email, String nome, String senha, String patioTurno, String perfil) {
        this(matricula, email, nome, senha, patioTurno, perfil, true);
    }

    public Operador(String matricula, String email, String nome, String senha, String patioTurno,
                    String perfil, boolean ativo) {
        this.matricula = matricula;
        this.email = email;
        this.nome = nome;
        this.senha = senha;
        this.patioTurno = patioTurno;
        this.perfil = (perfil != null && !perfil.isBlank()) ? perfil.trim().toUpperCase() : "OPERADOR";
        this.ativo = ativo;
    }

    public String getMatricula() {
        return matricula;
    }

    public String getEmail() {
        return email;
    }

    public boolean setEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        this.email = email.trim();
        return true;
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

    public String getSenha() {
        return senha;
    }

    public boolean setSenha(String novaSenha) {
        if (novaSenha == null || novaSenha.isBlank()) {
            return false;
        }
        this.senha = novaSenha;
        return true;
    }

    public String getPatioTurno() {
        return patioTurno;
    }

    public void setPatioTurno(String patioTurno) {
        if (patioTurno != null && !patioTurno.isBlank()) {
            this.patioTurno = patioTurno.trim();
        }
    }

    public String getPerfil() {
        return perfil;
    }

    public void setPerfil(String perfil) {
        if (perfil != null && !perfil.isBlank()) {
            this.perfil = perfil.trim().toUpperCase();
        }
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public boolean validarCredenciais(String login, String senhaInformada) {
        if (!ativo || login == null || senhaInformada == null) {
            return false;
        }
        boolean matchUsuario = login.equalsIgnoreCase(email) || login.equalsIgnoreCase(matricula);
        return matchUsuario && senha.equals(senhaInformada);
    }

    @Override
    public String toString() {
        return String.format("%s (%s) · %s", nome, matricula, patioTurno);
    }
}
