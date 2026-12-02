package Logs;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Modelo imutavel que representa um evento registrado pelo sistema de logs PSC Porto.
 */
public final class EventoLog {
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final long idSequencial;
    private final LocalDateTime dataHora;
    private final NivelLog nivel;
    private final CategoriaLog categoria;
    private final String modulo;
    private final String operador;
    private final String acao;
    private final String detalhes;
    private final Map<String, String> detalhesMapa;
    private final boolean sucesso;

    public EventoLog(long idSequencial, LocalDateTime dataHora, NivelLog nivel, CategoriaLog categoria,
                     String modulo, String operador, String acao, String detalhes, boolean sucesso) {
        this.idSequencial = idSequencial;
        this.dataHora = dataHora != null ? dataHora : LocalDateTime.now();
        this.nivel = nivel != null ? nivel : NivelLog.INFO;
        this.categoria = categoria != null ? categoria : CategoriaLog.SISTEMA;
        this.modulo = normalizarTexto(modulo, "Sistema");
        this.operador = normalizarTexto(operador, "SISTEMA");
        this.acao = normalizarTexto(acao, "Evento registrado");
        this.detalhes = detalhes != null ? detalhes.trim() : "";
        this.detalhesMapa = Collections.emptyMap();
        this.sucesso = sucesso;
    }

    public EventoLog(long idSequencial, LocalDateTime dataHora, NivelLog nivel, CategoriaLog categoria,
                     String modulo, String operador, String acao, Map<String, String> detalhesMapa, boolean sucesso) {
        this.idSequencial = idSequencial;
        this.dataHora = dataHora != null ? dataHora : LocalDateTime.now();
        this.nivel = nivel != null ? nivel : NivelLog.INFO;
        this.categoria = categoria != null ? categoria : CategoriaLog.SISTEMA;
        this.modulo = normalizarTexto(modulo, "Sistema");
        this.operador = normalizarTexto(operador, "SISTEMA");
        this.acao = normalizarTexto(acao, "Evento registrado");
        if (detalhesMapa != null && !detalhesMapa.isEmpty()) {
            this.detalhesMapa = Collections.unmodifiableMap(new LinkedHashMap<>(detalhesMapa));
            this.detalhes = formatarMapaDetalhes(this.detalhesMapa);
        } else {
            this.detalhesMapa = Collections.emptyMap();
            this.detalhes = "";
        }
        this.sucesso = sucesso;
    }

    public long getIdSequencial() {
        return idSequencial;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public String getHoraFormatada() {
        return dataHora.format(FORMATO_HORA);
    }

    public String getDataHoraFormatada() {
        return dataHora.format(FORMATO_DATA_HORA);
    }

    public NivelLog getNivel() {
        return nivel;
    }

    public CategoriaLog getCategoria() {
        return categoria;
    }

    public String getModulo() {
        return modulo;
    }

    public String getOperador() {
        return operador;
    }

    public String getAcao() {
        return acao;
    }

    public String getDetalhes() {
        return detalhes;
    }

    public Map<String, String> getDetalhesMapa() {
        return detalhesMapa;
    }

    public boolean isSucesso() {
        return sucesso;
    }

    private static String normalizarTexto(String texto, String padrao) {
        return (texto == null || texto.isBlank()) ? padrao : texto.trim();
    }

    private static String formatarMapaDetalhes(Map<String, String> mapa) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : mapa.entrySet()) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(entry.getKey()).append(": ").append(entry.getValue() != null ? entry.getValue() : "-");
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "[" + getHoraFormatada() + "] [" + nivel.getRotulo() + "] [" + categoria.getCodigoTerminal()
                + "] [" + operador + "] " + acao + (detalhes.isBlank() ? "" : " — " + detalhes);
    }
}
