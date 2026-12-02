package Api;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class ProvedorApi {
    private static int sequenciaId = 0;
    private static final DateTimeFormatter FMT_COMPLETO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    private static final DateTimeFormatter FMT_CURTO = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final String idApi;
    private String nome;
    private String urlEndpoint;
    private String tokenBearer;
    private UnidadePreco unidadePreco;
    private String campoJsonValor;
    private int intervaloMinutos;
    private boolean ativa;
    private boolean conectada;
    private LocalDateTime ultimaSincronizacao;
    private long ultimaLatenciaMs;

    public ProvedorApi(String nome, String urlEndpoint, String tokenBearer, UnidadePreco unidadePreco, String campoJsonValor, int intervaloMinutos) {
        ++sequenciaId;
        this.idApi = "API-" + sequenciaId;
        this.nome = nome;
        this.urlEndpoint = urlEndpoint;
        this.tokenBearer = tokenBearer == null ? "" : tokenBearer;
        this.unidadePreco = unidadePreco == null ? UnidadePreco.REAIS_POR_TONELADA : unidadePreco;
        this.campoJsonValor = (campoJsonValor == null || campoJsonValor.isBlank()) ? "data.preco_tonelada_brl" : campoJsonValor.trim();
        this.intervaloMinutos = Math.max(1, intervaloMinutos);
        this.ativa = false;
        this.conectada = false;
        this.ultimaLatenciaMs = 0;
    }

    private ProvedorApi(String idApi, String nome, String urlEndpoint, String tokenBearer, UnidadePreco unidadePreco, String campoJsonValor, int intervaloMinutos, boolean ativa, boolean conectada, LocalDateTime ultimaSincronizacao, long ultimaLatenciaMs) {
        this.idApi = idApi;
        this.nome = nome;
        this.urlEndpoint = urlEndpoint;
        this.tokenBearer = tokenBearer == null ? "" : tokenBearer;
        this.unidadePreco = unidadePreco == null ? UnidadePreco.REAIS_POR_TONELADA : unidadePreco;
        this.campoJsonValor = (campoJsonValor == null || campoJsonValor.isBlank()) ? "data.preco_tonelada_brl" : campoJsonValor.trim();
        this.intervaloMinutos = Math.max(1, intervaloMinutos);
        this.ativa = ativa;
        this.conectada = conectada;
        this.ultimaSincronizacao = ultimaSincronizacao;
        this.ultimaLatenciaMs = Math.max(0, ultimaLatenciaMs);
        if (idApi != null && idApi.startsWith("API-")) {
            try {
                int num = Integer.parseInt(idApi.substring(4).trim());
                if (num > sequenciaId) {
                    sequenciaId = num;
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public static ProvedorApi reconstruir(String idApi, String nome, String urlEndpoint, String tokenBearer, UnidadePreco unidadePreco, String campoJsonValor, int intervaloMinutos, boolean ativa, boolean conectada, LocalDateTime ultimaSincronizacao, long ultimaLatenciaMs) {
        if (idApi == null || idApi.isBlank()) {
            ProvedorApi nova = new ProvedorApi(nome, urlEndpoint, tokenBearer, unidadePreco, campoJsonValor, intervaloMinutos);
            nova.setAtiva(ativa);
            return nova;
        }
        return new ProvedorApi(idApi.trim(), nome, urlEndpoint, tokenBearer, unidadePreco, campoJsonValor, intervaloMinutos, ativa, conectada, ultimaSincronizacao, ultimaLatenciaMs);
    }

    public String getIdApi() {
        return idApi;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        if (nome != null && !nome.isBlank()) this.nome = nome.trim();
    }

    public String getUrlEndpoint() {
        return urlEndpoint;
    }

    public void setUrlEndpoint(String urlEndpoint) {
        if (urlEndpoint != null && !urlEndpoint.isBlank()) this.urlEndpoint = urlEndpoint.trim();
    }

    public String getTokenBearer() {
        return tokenBearer;
    }

    public void setTokenBearer(String tokenBearer) {
        this.tokenBearer = tokenBearer == null ? "" : tokenBearer.trim();
    }

    public UnidadePreco getUnidadePreco() {
        return unidadePreco;
    }

    public void setUnidadePreco(UnidadePreco unidadePreco) {
        if (unidadePreco != null) this.unidadePreco = unidadePreco;
    }

    public String getCampoJsonValor() {
        return campoJsonValor;
    }

    public void setCampoJsonValor(String campoJsonValor) {
        if (campoJsonValor != null && !campoJsonValor.isBlank()) this.campoJsonValor = campoJsonValor.trim();
    }

    public int getIntervaloMinutos() {
        return intervaloMinutos;
    }

    public void setIntervaloMinutos(int intervaloMinutos) {
        if (intervaloMinutos > 0) this.intervaloMinutos = intervaloMinutos;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public void setAtiva(boolean ativa) {
        this.ativa = ativa;
    }

    public boolean isConectada() {
        return conectada;
    }

    public LocalDateTime getUltimaSincronizacao() {
        return ultimaSincronizacao;
    }

    public long getUltimaLatenciaMs() {
        return ultimaLatenciaMs;
    }

    public void registrarStatusConexao(boolean conectada, long latenciaMs) {
        this.conectada = conectada;
        this.ultimaLatenciaMs = Math.max(0, latenciaMs);
        if (conectada) {
            this.ultimaSincronizacao = LocalDateTime.now();
        }
    }

    public String getStatusCurtoTopbar() {
        if (!conectada || ultimaSincronizacao == null) {
            return "API Desconectada";
        }
        return "API Conectada · " + ultimaSincronizacao.format(FMT_CURTO);
    }

    public String getStatusCompletoDashboard() {
        if (!conectada || ultimaSincronizacao == null) {
            return "API Desconectada · Sem sincronização";
        }
        return "API Conectada · " + ultimaSincronizacao.format(FMT_COMPLETO);
    }

    @Override
    public String toString() {
        return String.format("%s - %s (%s | %s | %s)", idApi, nome, unidadePreco.getSimbolo(), ativa ? "ATIVA" : "Standby", getStatusCurtoTopbar());
    }
}
