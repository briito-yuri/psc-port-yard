package Persistencia;

import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Operador;
import Objects.TurnoOperacional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Repositorio em planilha .xlsx para usuarios/funcionarios e turnos operacionais (Usuarios.xlsx).
 * Contem 2 abas:
 * 1. Usuarios (Matricula | Email | Nome | Senha | Patio_Turno | Perfil | Ativo)
 * 2. Turnos   (ID_Turno | Nome | Patio_Terminal | Horario_Inicio | Horario_Fim | Ativo)
 *
 * - Verifica automaticamente se Usuarios.xlsx ja existe; se nao existir, cria com o operador padrao e os 3 turnos padrao.
 * - Migra automaticamente planilhas antigas (1 aba) adicionando a aba Turnos sem perda de dados.
 * - Mantem a planilha protegida pela senha do codigo em disco (AES-256-GCM + protecao Excel).
 * - Oferece CRUD completo de usuarios e turnos sem precisar de banco de dados.
 */
public class RepositorioUsuariosXlsx {

    public static final String ABA_USUARIOS = "Usuarios";
    public static final String ABA_TURNOS = "Turnos";

    private static final List<String> CABECALHO = List.of(
            "Matricula", "Email", "Nome", "Senha", "Patio_Turno", "Perfil", "Ativo"
    );
    private static final List<String> CABECALHO_TURNOS = List.of(
            "ID_Turno", "Nome", "Patio_Terminal", "Horario_Inicio", "Horario_Fim", "Ativo"
    );

    private final Path caminhoArquivo;
    private final String senhaProtecao;

    public RepositorioUsuariosXlsx() {
        this(ConfiguracaoPersistencia.getCaminhoPlanilhaUsuarios(), ConfiguracaoPersistencia.getSenhaMestraPlanilha());
    }

    public RepositorioUsuariosXlsx(Path caminhoArquivo, String senhaProtecao) {
        this.caminhoArquivo = caminhoArquivo;
        this.senhaProtecao = senhaProtecao;
        boolean criadaAgora = garantirPlanilhaCriada();
        if (!criadaAgora) {
            garantirEsquemaCompleto();
            LoggerPorto.planilha(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioUsuariosXlsx",
                    "Planilha Usuarios.xlsx verificada",
                    "Arquivo existente: " + caminhoArquivo.getFileName()
                            + " · Abas: Usuarios + Turnos · Protegida em disco: "
                            + (estaProtegidaNoDisco() ? "Sim (AES-256-GCM)" : "Não")
            );
        }
    }

    public Path getCaminhoArquivo() {
        return caminhoArquivo;
    }

    /**
     * Verifica se a planilha Usuarios.xlsx ja foi criada.
     * Caso nao exista, cria automaticamente com o operador padrao e os 3 turnos padrao do sistema.
     * @return true se criou agora; false se ja existia.
     */
    public boolean garantirPlanilhaCriada() {
        if (Files.exists(caminhoArquivo)) {
            return false;
        }
        List<Operador> iniciais = new ArrayList<>();
        iniciais.add(new Operador(
                "PSC-001",
                "operador.estiva@pscporto.com.br",
                "Operador de Estiva",
                "porto2026",
                "Pátio Principal — Terminal de Exportação (Turno A · 06:00–14:00)",
                "ADMINISTRADOR"
        ));
        List<TurnoOperacional> turnosIniciais = criarTurnosPadrao();
        salvarPlanilhaCompleta(iniciais, turnosIniciais);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioUsuariosXlsx",
                "Planilha Usuarios.xlsx criada automaticamente (2 abas: Usuarios + Turnos)",
                "Arquivo: " + caminhoArquivo.getFileName()
                        + " · Operador padrão: PSC-001 (ADMINISTRADOR) · Turnos padrão: "
                        + turnosIniciais.size() + " · Criptografia AES-256-GCM ativa"
        );
        return true;
    }

    public boolean estaProtegidaNoDisco() {
        try {
            return CriptografiaPlanilha.estaTravadaNoDisco(caminhoArquivo);
        } catch (IOException e) {
            return false;
        }
    }

    // ==================== CRUD DE USUARIOS / FUNCIONARIOS ====================

    // READ (todos os usuarios cadastrados na planilha)
    public List<Operador> listarUsuarios() {
        garantirPlanilhaCriada();
        try {
            LinkedHashMap<String, List<List<String>>> abas = lerAbasPlanilha();
            return extrairUsuarios(abas);
        } catch (IOException e) {
            throw new RuntimeException("Erro ao ler a planilha de usuarios: " + caminhoArquivo, e);
        }
    }

    public int contarUsuarios() {
        return listarUsuarios().size();
    }

    // READ (por matricula ou e-mail)
    public Operador buscarPorLogin(String matriculaOuEmail) {
        if (matriculaOuEmail == null || matriculaOuEmail.isBlank()) {
            return null;
        }
        for (Operador op : listarUsuarios()) {
            if (matriculaOuEmail.equalsIgnoreCase(op.getMatricula())
                    || matriculaOuEmail.equalsIgnoreCase(op.getEmail())) {
                return op;
            }
        }
        return null;
    }

    // Autentica usuario diretamente contra a planilha Usuarios.xlsx
    public Operador validarCredenciais(String matriculaOuEmail, String senhaInformada) {
        if (matriculaOuEmail == null || senhaInformada == null) {
            return null;
        }
        for (Operador op : listarUsuarios()) {
            boolean matchIdentificador = matriculaOuEmail.equalsIgnoreCase(op.getMatricula())
                    || matriculaOuEmail.equalsIgnoreCase(op.getEmail());
            if (matchIdentificador && !op.isAtivo()) {
                LoggerPorto.seguranca(
                        CategoriaLog.AUTENTICACAO,
                        "RepositorioUsuariosXlsx",
                        "Login bloqueado (operador inativo em Usuarios.xlsx)",
                        "Matrícula: " + op.getMatricula() + " · Status: Ativo=false",
                        false
                );
                return null;
            }
            if (op.validarCredenciais(matriculaOuEmail, senhaInformada)) {
                return op;
            }
        }
        return null;
    }

    // CREATE
    public boolean cadastrarUsuario(Operador novoOperador) {
        if (novoOperador == null || novoOperador.getMatricula() == null || novoOperador.getMatricula().isBlank()
                || novoOperador.getEmail() == null || novoOperador.getEmail().isBlank()
                || novoOperador.getSenha() == null || novoOperador.getSenha().isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Cadastro de operador recusado",
                    "Dados obrigatórios ausentes (matrícula, e-mail ou senha)"
            );
            return false;
        }
        List<Operador> usuarios = listarUsuarios();
        for (Operador existente : usuarios) {
            if (existente.getMatricula().equalsIgnoreCase(novoOperador.getMatricula())
                    || existente.getEmail().equalsIgnoreCase(novoOperador.getEmail())) {
                LoggerPorto.alerta(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Cadastro de operador ignorado (já cadastrado)",
                        "Matrícula: " + novoOperador.getMatricula() + " · E-mail: " + novoOperador.getEmail()
                );
                return false;
            }
        }
        usuarios.add(novoOperador);
        salvarListaUsuarios(usuarios);
        LoggerPorto.sucesso(
                CategoriaLog.USUARIOS,
                "RepositorioUsuariosXlsx",
                "Operador cadastrado em Usuarios.xlsx",
                "Matrícula: " + novoOperador.getMatricula() + " · Nome: " + novoOperador.getNome()
                        + " · E-mail: " + novoOperador.getEmail() + " · Perfil: " + novoOperador.getPerfil()
        );
        return true;
    }

    // UPDATE (assinatura original mantida 100% retrocompativel)
    public boolean atualizarUsuario(String matricula, String novoNome, String novoEmail,
                                    String novaSenha, String novoPatioTurno, String novoPerfil) {
        return atualizarUsuario(matricula, novoNome, novoEmail, novaSenha, novoPatioTurno, novoPerfil, null);
    }

    // UPDATE completo (inclui status Ativo opcional + protecao do ultimo administrador ativo)
    public boolean atualizarUsuario(String matricula, String novoNome, String novoEmail,
                                    String novaSenha, String novoPatioTurno, String novoPerfil, Boolean novoAtivo) {
        if (matricula == null || matricula.isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Atualização de operador recusada",
                    "Matrícula não informada"
            );
            return false;
        }
        String matAlvo = matricula.trim();
        List<Operador> usuarios = listarUsuarios();
        Operador alvo = null;
        for (Operador op : usuarios) {
            if (op.getMatricula().equalsIgnoreCase(matAlvo)) {
                alvo = op;
                break;
            }
        }
        if (alvo == null) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Atualização de operador falhou",
                    "Matrícula não encontrada em Usuarios.xlsx: " + matAlvo
            );
            return false;
        }

        // Evita colisao de e-mail com outro operador
        if (novoEmail != null && !novoEmail.isBlank()) {
            String emailTrim = novoEmail.trim();
            for (Operador outro : usuarios) {
                if (!outro.getMatricula().equalsIgnoreCase(matAlvo)
                        && outro.getEmail().equalsIgnoreCase(emailTrim)) {
                    LoggerPorto.alerta(
                            CategoriaLog.USUARIOS,
                            "RepositorioUsuariosXlsx",
                            "Atualização de operador recusada (e-mail duplicado)",
                            "Matrícula: " + matAlvo + " · E-mail já em uso por " + outro.getMatricula()
                    );
                    return false;
                }
            }
        }

        // Protecao do ultimo usuario ativo e ultimo administrador ativo
        boolean ehAdminAtivo = alvo.isAtivo() && isPerfilAdministrador(alvo.getPerfil());
        boolean vaiDesativar = Boolean.FALSE.equals(novoAtivo);
        boolean vaiPerderAdmin = novoPerfil != null && !novoPerfil.isBlank() && !isPerfilAdministrador(novoPerfil);

        if (vaiDesativar) {
            long outrosAtivos = usuarios.stream()
                    .filter(op -> op.isAtivo() && !op.getMatricula().equalsIgnoreCase(matAlvo))
                    .count();
            if (outrosAtivos == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Desativação de operador bloqueada (último usuário ativo)",
                        "Matrícula: " + matAlvo,
                        false
                );
                return false;
            }
        }
        if (ehAdminAtivo && (vaiDesativar || vaiPerderAdmin)) {
            long outrosAdminsAtivos = contarOutrosAdministradoresAtivos(usuarios, matAlvo);
            if (outrosAdminsAtivos == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Alteração de operador bloqueada (último administrador ativo)",
                        "Não é permitido desativar ou rebaixar o último administrador ativo (" + matAlvo + ")",
                        false
                );
                return false;
            }
        }

        if (novoNome != null && !novoNome.isBlank()) alvo.setNome(novoNome);
        if (novoEmail != null && !novoEmail.isBlank()) alvo.setEmail(novoEmail);
        if (novaSenha != null && !novaSenha.isBlank()) alvo.setSenha(novaSenha);
        if (novoPatioTurno != null && !novoPatioTurno.isBlank()) alvo.setPatioTurno(novoPatioTurno);
        if (novoPerfil != null && !novoPerfil.isBlank()) alvo.setPerfil(novoPerfil);
        if (novoAtivo != null) alvo.setAtivo(novoAtivo);

        salvarListaUsuarios(usuarios);
        LoggerPorto.planilha(
                CategoriaLog.USUARIOS,
                "RepositorioUsuariosXlsx",
                "Operador atualizado em Usuarios.xlsx",
                "Matrícula: " + matAlvo
                        + (novoPatioTurno != null && !novoPatioTurno.isBlank() ? " · Turno: " + novoPatioTurno : "")
                        + (novoPerfil != null && !novoPerfil.isBlank() ? " · Perfil: " + alvo.getPerfil() : "")
                        + (novoAtivo != null ? " · Ativo: " + alvo.isAtivo() : "")
        );
        return true;
    }

    // DELETE (impede excluir o ultimo usuario restante e o ultimo administrador ativo)
    public boolean removerUsuario(String matricula) {
        if (matricula == null || matricula.isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Remoção de operador recusada",
                    "Matrícula não informada"
            );
            return false;
        }
        String matAlvo = matricula.trim();
        List<Operador> usuarios = listarUsuarios();
        if (usuarios.size() <= 1) {
            LoggerPorto.seguranca(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Remoção de operador bloqueada (último usuário)",
                    "Não é permitido remover o último operador restante (" + matAlvo + ")",
                    false
            );
            return false;
        }
        Operador alvo = null;
        for (Operador op : usuarios) {
            if (op.getMatricula().equalsIgnoreCase(matAlvo)) {
                alvo = op;
                break;
            }
        }
        if (alvo == null) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Remoção de operador falhou",
                    "Matrícula não encontrada: " + matAlvo
            );
            return false;
        }
        if (alvo.isAtivo() && isPerfilAdministrador(alvo.getPerfil())) {
            long outrosAdminsAtivos = contarOutrosAdministradoresAtivos(usuarios, matAlvo);
            if (outrosAdminsAtivos == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Remoção de operador bloqueada (último administrador ativo)",
                        "Não é permitido remover o último administrador ativo do sistema (" + matAlvo + ")",
                        false
                );
                return false;
            }
        }

        boolean removido = usuarios.removeIf(op -> op.getMatricula().equalsIgnoreCase(matAlvo));
        if (removido) {
            salvarListaUsuarios(usuarios);
            LoggerPorto.operacao(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Operador removido de Usuarios.xlsx",
                    "Matrícula removida: " + matAlvo + " · Usuários restantes: " + usuarios.size()
            );
        }
        return removido;
    }

    // UPDATE status Ativo (impede desativar o ultimo usuario ativo ou o ultimo administrador ativo)
    public boolean alterarStatusUsuario(String matricula, boolean ativo) {
        if (matricula == null || matricula.isBlank()) {
            return false;
        }
        String matAlvo = matricula.trim();
        List<Operador> usuarios = listarUsuarios();
        Operador alvo = null;
        for (Operador op : usuarios) {
            if (op.getMatricula().equalsIgnoreCase(matAlvo)) {
                alvo = op;
                break;
            }
        }
        if (alvo == null) {
            return false;
        }
        if (!ativo) {
            long ativosRestantes = usuarios.stream()
                    .filter(op -> op.isAtivo() && !op.getMatricula().equalsIgnoreCase(matAlvo))
                    .count();
            if (ativosRestantes == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Desativação de operador bloqueada (último usuário ativo)",
                        "Matrícula: " + matAlvo,
                        false
                );
                return false;
            }
            if (alvo.isAtivo() && isPerfilAdministrador(alvo.getPerfil())
                    && contarOutrosAdministradoresAtivos(usuarios, matAlvo) == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Desativação de operador bloqueada (último administrador ativo)",
                        "Matrícula: " + matAlvo,
                        false
                );
                return false;
            }
        }
        alvo.setAtivo(ativo);
        salvarListaUsuarios(usuarios);
        LoggerPorto.planilha(
                CategoriaLog.USUARIOS,
                "RepositorioUsuariosXlsx",
                "Status de operador atualizado em Usuarios.xlsx",
                "Matrícula: " + matAlvo + " · Ativo: " + ativo
        );
        return true;
    }

    // ==================== CRUD DE TURNOS OPERACIONAIS (ABA 2: Turnos) ====================

    public List<TurnoOperacional> listarTurnos() {
        garantirPlanilhaCriada();
        try {
            LinkedHashMap<String, List<List<String>>> abas = lerAbasPlanilha();
            List<TurnoOperacional> turnos = extrairTurnos(abas);
            if (turnos.isEmpty()) {
                turnos = criarTurnosPadrao();
                salvarListaTurnos(turnos);
            }
            return turnos;
        } catch (IOException e) {
            throw new RuntimeException("Erro ao ler a aba Turnos da planilha de usuarios: " + caminhoArquivo, e);
        }
    }

    public int contarTurnos() {
        return listarTurnos().size();
    }

    public TurnoOperacional buscarTurnoPorId(String idTurno) {
        if (idTurno == null || idTurno.isBlank()) {
            return null;
        }
        for (TurnoOperacional t : listarTurnos()) {
            if (idTurno.trim().equalsIgnoreCase(t.getIdTurno())) {
                return t;
            }
        }
        return null;
    }

    public boolean cadastrarTurno(TurnoOperacional novoTurno) {
        if (novoTurno == null
                || novoTurno.getNome() == null || novoTurno.getNome().isBlank()
                || novoTurno.getPatioTerminal() == null || novoTurno.getPatioTerminal().isBlank()
                || novoTurno.getHorarioInicio() == null || novoTurno.getHorarioInicio().isBlank()
                || novoTurno.getHorarioFim() == null || novoTurno.getHorarioFim().isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Cadastro de turno recusado",
                    "Dados obrigatórios ausentes (nome, pátio/terminal, horário início ou fim)"
            );
            return false;
        }
        List<TurnoOperacional> turnos = listarTurnos();
        for (TurnoOperacional existente : turnos) {
            if (existente.getIdTurno().equalsIgnoreCase(novoTurno.getIdTurno())) {
                LoggerPorto.alerta(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Cadastro de turno ignorado (ID já existente)",
                        "ID_Turno: " + novoTurno.getIdTurno()
                );
                return false;
            }
            boolean mesmaDefinicao = existente.getNome().equalsIgnoreCase(novoTurno.getNome())
                    && existente.getPatioTerminal().equalsIgnoreCase(novoTurno.getPatioTerminal())
                    && existente.getHorarioInicio().equalsIgnoreCase(novoTurno.getHorarioInicio())
                    && existente.getHorarioFim().equalsIgnoreCase(novoTurno.getHorarioFim());
            if (mesmaDefinicao) {
                LoggerPorto.alerta(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Cadastro de turno ignorado (turno duplicado)",
                        novoTurno.getDescricaoCompleta()
                );
                return false;
            }
        }
        turnos.add(novoTurno);
        salvarListaTurnos(turnos);
        LoggerPorto.sucesso(
                CategoriaLog.USUARIOS,
                "RepositorioUsuariosXlsx",
                "Turno operacional cadastrado em Usuarios.xlsx (aba Turnos)",
                novoTurno.toString()
        );
        return true;
    }

    public boolean removerTurno(String idTurno) {
        if (idTurno == null || idTurno.isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Remoção de turno recusada",
                    "ID do turno não informado"
            );
            return false;
        }
        String alvoId = idTurno.trim();
        List<TurnoOperacional> turnos = listarTurnos();
        TurnoOperacional alvo = null;
        for (TurnoOperacional t : turnos) {
            if (t.getIdTurno().equalsIgnoreCase(alvoId)) {
                alvo = t;
                break;
            }
        }
        if (alvo == null) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Remoção de turno falhou",
                    "ID_Turno não encontrado: " + alvoId
            );
            return false;
        }
        if (alvo.isAtivo()) {
            long outrosAtivos = turnos.stream()
                    .filter(t -> t.isAtivo() && !t.getIdTurno().equalsIgnoreCase(alvoId))
                    .count();
            if (outrosAtivos == 0) {
                LoggerPorto.seguranca(
                        CategoriaLog.USUARIOS,
                        "RepositorioUsuariosXlsx",
                        "Remoção de turno bloqueada (último turno ativo)",
                        "Não é permitido remover o último turno ativo do sistema (" + alvoId + ")",
                        false
                );
                return false;
            }
        }
        boolean removido = turnos.removeIf(t -> t.getIdTurno().equalsIgnoreCase(alvoId));
        if (removido) {
            salvarListaTurnos(turnos);
            LoggerPorto.operacao(
                    CategoriaLog.USUARIOS,
                    "RepositorioUsuariosXlsx",
                    "Turno operacional removido de Usuarios.xlsx (aba Turnos)",
                    "ID removido: " + alvoId + " (" + alvo.getNome() + ") · Turnos restantes: " + turnos.size()
            );
        }
        return removido;
    }

    /**
     * Exporta opcionalmente uma copia .xlsx descriptografada (mantendo protecao interna do Excel)
     * caso o usuario queira abrir para conferencia no Excel/Numbers.
     */
    public void exportarCopiaAberta(Path destinoXlsx) throws IOException {
        garantirPlanilhaCriada();
        byte[] bytesAbertos = CriptografiaPlanilha.lerArquivoTravadoEmMemoria(caminhoArquivo, senhaProtecao);
        Path pai = destinoXlsx.getParent();
        if (pai != null && !Files.exists(pai)) {
            Files.createDirectories(pai);
        }
        Files.write(destinoXlsx, bytesAbertos);
        LoggerPorto.planilha(
                CategoriaLog.PERSISTENCIA_XLSX,
                "RepositorioUsuariosXlsx",
                "Cópia aberta de Usuarios.xlsx exportada",
                "Destino: " + destinoXlsx
        );
    }

    // ==================== MIGRACAO E PERSISTENCIA INTERNA ====================

    private void garantirEsquemaCompleto() {
        try {
            LinkedHashMap<String, List<List<String>>> abas = lerAbasPlanilha();
            List<List<String>> linhasUsuarios = abas.getOrDefault(ABA_USUARIOS, List.of());
            List<List<String>> linhasTurnos = abas.getOrDefault(ABA_TURNOS, List.of());

            boolean precisaMigrarColunaAtivo = linhasUsuarios.isEmpty() || linhasUsuarios.get(0).size() < CABECALHO.size();
            boolean precisaCriarAbaTurnos = !abas.containsKey(ABA_TURNOS) || linhasTurnos.size() <= 1;

            if (precisaMigrarColunaAtivo || precisaCriarAbaTurnos) {
                List<Operador> usuarios = extrairUsuarios(abas);
                List<TurnoOperacional> turnos = precisaCriarAbaTurnos ? criarTurnosPadrao() : extrairTurnos(abas);
                if (turnos.isEmpty()) {
                    turnos = criarTurnosPadrao();
                }
                salvarPlanilhaCompleta(usuarios, turnos);
                LoggerPorto.planilha(
                        CategoriaLog.PERSISTENCIA_XLSX,
                        "RepositorioUsuariosXlsx",
                        "Planilha Usuarios.xlsx migrada automaticamente (2 abas: Usuarios + Turnos)",
                        "Operadores preservados: " + usuarios.size()
                                + " · Turnos garantidos: " + turnos.size()
                                + (precisaMigrarColunaAtivo ? " · Coluna Ativo normalizada" : "")
                                + (precisaCriarAbaTurnos ? " · Aba Turnos criada com 3 turnos padrão" : "")
                );
            }
        } catch (IOException e) {
            LoggerPorto.alerta(
                    CategoriaLog.PERSISTENCIA_XLSX,
                    "RepositorioUsuariosXlsx",
                    "Aviso ao verificar esquema de Usuarios.xlsx",
                    e.getMessage()
            );
        }
    }

    private LinkedHashMap<String, List<List<String>>> lerAbasPlanilha() throws IOException {
        byte[] bytesAbertos = CriptografiaPlanilha.lerArquivoTravadoEmMemoria(caminhoArquivo, senhaProtecao);
        return MotorXlsx.lerDeBytes(bytesAbertos);
    }

    private List<Operador> extrairUsuarios(LinkedHashMap<String, List<List<String>>> abas) {
        List<List<String>> linhas = abas.getOrDefault(ABA_USUARIOS, List.of());
        List<Operador> usuarios = new ArrayList<>();
        for (int i = 1; i < linhas.size(); i++) {
            List<String> col = linhas.get(i);
            String matricula = valor(col, 0);
            String email = valor(col, 1);
            String nome = valor(col, 2);
            String senha = valor(col, 3);
            String turno = valor(col, 4);
            String perfil = valor(col, 5);
            String ativoRaw = valor(col, 6);
            boolean ativo = ativoRaw.isBlank() || !"false".equalsIgnoreCase(ativoRaw);
            if (!matricula.isBlank() && !email.isBlank()) {
                usuarios.add(new Operador(matricula, email, nome, senha, turno, perfil, ativo));
            }
        }
        return usuarios;
    }

    private List<TurnoOperacional> extrairTurnos(LinkedHashMap<String, List<List<String>>> abas) {
        List<List<String>> linhas = abas.getOrDefault(ABA_TURNOS, List.of());
        List<TurnoOperacional> turnos = new ArrayList<>();
        for (int i = 1; i < linhas.size(); i++) {
            List<String> col = linhas.get(i);
            String idTurno = valor(col, 0);
            String nome = valor(col, 1);
            String patioTerminal = valor(col, 2);
            String horarioInicio = valor(col, 3);
            String horarioFim = valor(col, 4);
            String ativoRaw = valor(col, 5);
            boolean ativo = ativoRaw.isBlank() || !"false".equalsIgnoreCase(ativoRaw);
            if (!idTurno.isBlank() || !nome.isBlank()) {
                turnos.add(TurnoOperacional.reconstruir(idTurno, nome, patioTerminal, horarioInicio, horarioFim, ativo));
            }
        }
        return turnos;
    }

    private static List<TurnoOperacional> criarTurnosPadrao() {
        List<TurnoOperacional> padrao = new ArrayList<>();
        padrao.add(TurnoOperacional.reconstruir(
                "TRN-A", "Turno A", "Pátio Principal — Terminal de Exportação", "06:00", "14:00", true
        ));
        padrao.add(TurnoOperacional.reconstruir(
                "TRN-B", "Turno B", "Pátio Principal — Terminal de Exportação", "14:00", "22:00", true
        ));
        padrao.add(TurnoOperacional.reconstruir(
                "TRN-C", "Turno C", "Pátio Principal — Terminal de Exportação", "22:00", "06:00", true
        ));
        return padrao;
    }

    private void salvarListaUsuarios(List<Operador> usuarios) {
        List<TurnoOperacional> turnosAtuais;
        if (Files.exists(caminhoArquivo)) {
            try {
                turnosAtuais = extrairTurnos(lerAbasPlanilha());
                if (turnosAtuais.isEmpty()) {
                    turnosAtuais = criarTurnosPadrao();
                }
            } catch (IOException e) {
                turnosAtuais = criarTurnosPadrao();
            }
        } else {
            turnosAtuais = criarTurnosPadrao();
        }
        salvarPlanilhaCompleta(usuarios, turnosAtuais);
    }

    private void salvarListaTurnos(List<TurnoOperacional> turnos) {
        List<Operador> usuariosAtuais;
        if (Files.exists(caminhoArquivo)) {
            try {
                usuariosAtuais = extrairUsuarios(lerAbasPlanilha());
            } catch (IOException e) {
                usuariosAtuais = new ArrayList<>();
            }
        } else {
            usuariosAtuais = new ArrayList<>();
        }
        salvarPlanilhaCompleta(usuariosAtuais, turnos);
    }

    private void salvarPlanilhaCompleta(List<Operador> usuarios, List<TurnoOperacional> turnos) {
        try {
            List<List<String>> linhasUsuarios = new ArrayList<>();
            linhasUsuarios.add(CABECALHO);
            if (usuarios != null) {
                for (Operador op : usuarios) {
                    linhasUsuarios.add(List.of(
                            seguro(op.getMatricula()),
                            seguro(op.getEmail()),
                            seguro(op.getNome()),
                            seguro(op.getSenha()),
                            seguro(op.getPatioTurno()),
                            seguro(op.getPerfil()),
                            String.valueOf(op.isAtivo())
                    ));
                }
            }

            List<List<String>> linhasTurnos = new ArrayList<>();
            linhasTurnos.add(CABECALHO_TURNOS);
            List<TurnoOperacional> listaTurnos = (turnos != null && !turnos.isEmpty()) ? turnos : criarTurnosPadrao();
            for (TurnoOperacional t : listaTurnos) {
                linhasTurnos.add(List.of(
                        seguro(t.getIdTurno()),
                        seguro(t.getNome()),
                        seguro(t.getPatioTerminal()),
                        seguro(t.getHorarioInicio()),
                        seguro(t.getHorarioFim()),
                        String.valueOf(t.isAtivo())
                ));
            }

            LinkedHashMap<String, List<List<String>>> abas = new LinkedHashMap<>();
            abas.put(ABA_USUARIOS, linhasUsuarios);
            abas.put(ABA_TURNOS, linhasTurnos);

            byte[] bytesXlsx = MotorXlsx.escreverParaBytes(abas, senhaProtecao);
            CriptografiaPlanilha.gravarArquivoTravado(caminhoArquivo, bytesXlsx, senhaProtecao);
        } catch (IOException e) {
            throw new RuntimeException("Erro ao salvar planilha de usuarios: " + caminhoArquivo, e);
        }
    }

    private static boolean isPerfilAdministrador(String perfil) {
        return perfil != null && "ADMINISTRADOR".equalsIgnoreCase(perfil.trim());
    }

    private static long contarOutrosAdministradoresAtivos(List<Operador> usuarios, String matriculaIgnorada) {
        return usuarios.stream()
                .filter(op -> op.isAtivo()
                        && isPerfilAdministrador(op.getPerfil())
                        && !op.getMatricula().equalsIgnoreCase(matriculaIgnorada))
                .count();
    }

    private static String valor(List<String> colunas, int idx) {
        return (colunas != null && idx < colunas.size() && colunas.get(idx) != null)
                ? colunas.get(idx).trim()
                : "";
    }

    private static String seguro(String s) {
        return s == null ? "" : s;
    }
}
