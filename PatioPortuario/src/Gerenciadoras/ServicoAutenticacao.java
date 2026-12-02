package Gerenciadoras;

import Api.GerenciadorApisCotacao;
import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Operador;
import Objects.TurnoOperacional;
import Persistencia.RepositorioPatioXlsx;
import Persistencia.RepositorioUsuariosXlsx;

import java.util.List;

/**
 * Servico de autenticacao operacional integrado diretamente as planilhas .xlsx:
 * - Valida login/senha na planilha Usuarios.xlsx (criada automaticamente se nao existir).
 * - Ao logar com sucesso, destrava PatioPortuario.xlsx com a senha do codigo para liberar o CRUD.
 * - Ao deslogar, salva (quando solicitado) e trava novamente PatioPortuario.xlsx no disco.
 */
public class ServicoAutenticacao {
    private final RepositorioUsuariosXlsx repositorioUsuarios;
    private final RepositorioPatioXlsx repositorioPatio;
    private Operador operadorLogado;

    public ServicoAutenticacao() {
        this(new RepositorioUsuariosXlsx(), new RepositorioPatioXlsx());
    }

    public ServicoAutenticacao(RepositorioUsuariosXlsx repositorioUsuarios, RepositorioPatioXlsx repositorioPatio) {
        this.repositorioUsuarios = repositorioUsuarios != null ? repositorioUsuarios : new RepositorioUsuariosXlsx();
        this.repositorioPatio = repositorioPatio != null ? repositorioPatio : new RepositorioPatioXlsx();
    }

    public RepositorioUsuariosXlsx getRepositorioUsuarios() {
        return repositorioUsuarios;
    }

    public RepositorioPatioXlsx getRepositorioPatio() {
        return repositorioPatio;
    }

    public boolean cadastrarOperador(Operador operador) {
        return repositorioUsuarios.cadastrarUsuario(operador);
    }

    public boolean atualizarOperador(String matricula, String novoNome, String novoEmail,
                                     String novaSenha, String novoPatioTurno, String novoPerfil) {
        return atualizarOperador(matricula, novoNome, novoEmail, novaSenha, novoPatioTurno, novoPerfil, null);
    }

    public boolean atualizarOperador(String matricula, String novoNome, String novoEmail,
                                     String novaSenha, String novoPatioTurno, String novoPerfil, Boolean ativo) {
        if (Boolean.FALSE.equals(ativo) && operadorLogado != null
                && matricula != null && operadorLogado.getMatricula().equalsIgnoreCase(matricula.trim())) {
            LoggerPorto.seguranca(
                    CategoriaLog.USUARIOS,
                    "ServicoAutenticacao",
                    "Auto-desativação de operador bloqueada",
                    "Operador logado (" + matricula + ") não pode desativar a própria conta",
                    false
            );
            return false;
        }
        boolean ok = repositorioUsuarios.atualizarUsuario(
                matricula, novoNome, novoEmail, novaSenha, novoPatioTurno, novoPerfil, ativo
        );
        if (ok && operadorLogado != null && matricula != null
                && operadorLogado.getMatricula().equalsIgnoreCase(matricula.trim())) {
            Operador atualizado = repositorioUsuarios.buscarPorLogin(matricula.trim());
            if (atualizado != null) {
                this.operadorLogado = atualizado;
            }
        }
        return ok;
    }

    public boolean removerOperador(String matricula) {
        if (operadorLogado != null && matricula != null
                && operadorLogado.getMatricula().equalsIgnoreCase(matricula.trim())) {
            LoggerPorto.seguranca(
                    CategoriaLog.USUARIOS,
                    "ServicoAutenticacao",
                    "Auto-remoção de operador bloqueada",
                    "Operador logado (" + matricula + ") não pode remover a própria conta",
                    false
            );
            return false;
        }
        return repositorioUsuarios.removerUsuario(matricula);
    }

    public boolean alterarStatusOperador(String matricula, boolean ativo) {
        if (!ativo && operadorLogado != null && matricula != null
                && operadorLogado.getMatricula().equalsIgnoreCase(matricula.trim())) {
            LoggerPorto.seguranca(
                    CategoriaLog.USUARIOS,
                    "ServicoAutenticacao",
                    "Auto-desativação de operador bloqueada",
                    "Operador logado (" + matricula + ") não pode desativar a própria conta",
                    false
            );
            return false;
        }
        return repositorioUsuarios.alterarStatusUsuario(matricula, ativo);
    }

    public List<Operador> listarOperadores() {
        return repositorioUsuarios.listarUsuarios();
    }

    public List<TurnoOperacional> listarTurnos() {
        return repositorioUsuarios.listarTurnos();
    }

    public boolean cadastrarTurno(TurnoOperacional turno) {
        return repositorioUsuarios.cadastrarTurno(turno);
    }

    public boolean removerTurno(String idTurno) {
        return repositorioUsuarios.removerTurno(idTurno);
    }

    public boolean alterarTurnoOperador(String matricula, String novoPatioTurno) {
        if (matricula == null || matricula.isBlank() || novoPatioTurno == null || novoPatioTurno.isBlank()) {
            LoggerPorto.alerta(
                    CategoriaLog.USUARIOS,
                    "ServicoAutenticacao",
                    "Alteração de turno do operador recusada",
                    "Matrícula ou novo turno não informado"
            );
            return false;
        }
        boolean ok = atualizarOperador(matricula, null, null, null, novoPatioTurno.trim(), null, null);
        if (ok) {
            LoggerPorto.operacao(
                    CategoriaLog.USUARIOS,
                    "ServicoAutenticacao",
                    "Turno do operador alterado",
                    "Matrícula: " + matricula.trim() + " · Novo turno: " + novoPatioTurno.trim()
            );
        }
        return ok;
    }

    public boolean autenticar(String matriculaOuEmail, String senha) {
        Operador op = repositorioUsuarios.validarCredenciais(matriculaOuEmail, senha);
        if (op == null) {
            LoggerPorto.seguranca(
                    CategoriaLog.AUTENTICACAO,
                    "ServicoAutenticacao",
                    "Tentativa de login recusada",
                    "Credenciais inválidas para identificador: "
                            + (matriculaOuEmail == null || matriculaOuEmail.isBlank() ? "<vazio>" : matriculaOuEmail),
                    false
            );
            return false;
        }
        // O turno e sempre o atribuido previamente ao funcionario em Usuarios.xlsx (nao escolhido no login)
        this.operadorLogado = op;
        LoggerPorto.definirOperadorAtual(op.getMatricula());
        LoggerPorto.sucesso(
                CategoriaLog.AUTENTICACAO,
                "ServicoAutenticacao",
                "Login operacional autenticado",
                "Operador: " + op.getNome() + " (" + op.getMatricula() + ") · E-mail: " + op.getEmail()
                        + " · Perfil: " + op.getPerfil() + " · Turno atribuído: " + op.getPatioTurno()
        );
        // Destrava PatioPortuario.xlsx usando a senha interna do codigo e libera o CRUD!
        repositorioPatio.desbloquearParaCrud(op.getMatricula());
        AuditoriaPorto.registrarEvento(
                "LOGIN",
                "Acesso operacional: " + op.getNome() + " (" + op.getMatricula() + ")",
                0,
                "ativo"
        );
        return true;
    }

    // Sobrecarga mantida para retrocompatibilidade; ignora turno informado no login e respeita o turno atribuido em Usuarios.xlsx
    public boolean autenticar(String matriculaOuEmail, String senha, String patioTurnoIgnorado) {
        return autenticar(matriculaOuEmail, senha);
    }

    /**
     * Encerra a sessao sem gravar alteracoes adicionais, travando a planilha no disco.
     */
    public void encerrarSessao() {
        encerrarSessaoESalvar(null, null);
    }

    /**
     * Salva todo o estado atual do patio/APIs/auditoria na planilha .xlsx e trava novamente no logout.
     */
    public void encerrarSessaoESalvar(GestorPatio gestor, GerenciadorApisCotacao apiManager) {
        if (operadorLogado != null) {
            String matricula = operadorLogado.getMatricula();
            String nome = operadorLogado.getNome();
            AuditoriaPorto.registrarEvento(
                    "LOGOUT",
                    "Sessão encerrada: " + matricula,
                    0,
                    "encerrado"
            );
            if (gestor != null && repositorioPatio.isDesbloqueada()) {
                repositorioPatio.salvarEstadoCompleto(gestor, apiManager);
            }
            repositorioPatio.travarPlanilha();
            operadorLogado = null;
            LoggerPorto.seguranca(
                    CategoriaLog.AUTENTICACAO,
                    "ServicoAutenticacao",
                    "Logout operacional concluído",
                    "Operador: " + nome + " (" + matricula + ") · Sessão encerrada e planilha travada em disco",
                    true
            );
            LoggerPorto.limparOperadorAtual();
        } else if (repositorioPatio.isDesbloqueada()) {
            repositorioPatio.travarPlanilha();
            LoggerPorto.limparOperadorAtual();
        }
    }

    public boolean isAutenticado() {
        return operadorLogado != null;
    }

    public Operador getOperadorLogado() {
        return operadorLogado;
    }
}
