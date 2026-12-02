package Logs;

/**
 * Categorias funcionais que cobrem todas as areas do sistema PSC Porto.
 */
public enum CategoriaLog {
    SISTEMA("Sistema", "SISTEMA"),
    AUTENTICACAO("Autenticação", "AUTENTICACAO"),
    USUARIOS("Usuários", "USUARIOS"),
    NAVIO("Navio", "NAVIO"),
    CARGA("Carga", "CARGA"),
    PERSONALIZACAO("Personalização", "PERSONALIZACAO"),
    ESTIVA("Estiva", "ESTIVA"),
    TRANSBORDO("Transbordo", "TRANSBORDO"),
    DESPACHO("Despacho", "DESPACHO"),
    AUDITORIA("Auditoria", "AUDITORIA"),
    API_COTACAO("API Cotação", "API_COTACAO"),
    DASHBOARD("Dashboard", "DASHBOARD"),
    PERSISTENCIA_XLSX("Persistência XLSX", "PERSISTENCIA"),
    SEGURANCA("Segurança", "SEGURANCA"),
    WEB("Web", "WEB");

    private final String rotulo;
    private final String codigoTerminal;

    CategoriaLog(String rotulo, String codigoTerminal) {
        this.rotulo = rotulo;
        this.codigoTerminal = codigoTerminal;
    }

    public String getRotulo() {
        return rotulo;
    }

    public String getCodigoTerminal() {
        return codigoTerminal;
    }

    public String formatarTerminal() {
        return String.format("%-14s", codigoTerminal);
    }
}
