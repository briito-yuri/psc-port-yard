package Objects;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Entidade estruturada para registrar todas as operacoes de patio e estiva.
 * Persistida na aba Historico_Operacoes de PatioPortuario.xlsx.
 */
public class RegistroOperacao {
    public static final String TIPO_EMBARQUE = "EMBARQUE";
    public static final String TIPO_DESCARGA = "DESCARGA";
    public static final String TIPO_TRANSBORDO = "TRANSBORDO";
    public static final String TIPO_DESPACHO = "DESPACHO";
    public static final String TIPO_PERSONALIZACAO_NAVIO = "PERSONALIZACAO_NAVIO";
    public static final String TIPO_PERSONALIZACAO_CARGA = "PERSONALIZACAO_CARGA";
    public static final String TIPO_AJUSTE_PESO = "AJUSTE_PESO";
    public static final String TIPO_REMOCAO = "REMOCAO";
    public static final String TIPO_BLOQUEIO_90 = "BLOQUEIO_90";

    private static final DateTimeFormatter DATA_HORA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static int sequencialId = 0;

    private final String idOperacao;
    private final LocalDateTime dataHora;
    private final String tipoOperacao;
    private final String idCarga;
    private final String origem;
    private final String destino;
    private final double pesoToneladas;
    private final String operador;
    private final String resumo;

    public RegistroOperacao(String tipoOperacao, String idCarga, String origem, String destino,
                            double pesoToneladas, String operador, String resumo) {
        this(gerarProximoId(), LocalDateTime.now(), tipoOperacao, idCarga, origem, destino,
                pesoToneladas, operador, resumo);
    }

    public RegistroOperacao(String idOperacao, LocalDateTime dataHora, String tipoOperacao, String idCarga,
                            String origem, String destino, double pesoToneladas, String operador, String resumo) {
        this.idOperacao = (idOperacao != null && !idOperacao.isBlank()) ? idOperacao.trim() : gerarProximoId();
        this.dataHora = dataHora != null ? dataHora : LocalDateTime.now();
        this.tipoOperacao = (tipoOperacao != null && !tipoOperacao.isBlank()) ? tipoOperacao.trim().toUpperCase() : "OPERACAO";
        this.idCarga = (idCarga != null && !idCarga.isBlank()) ? idCarga.trim() : "-";
        this.origem = (origem != null && !origem.isBlank()) ? origem.trim() : "-";
        this.destino = (destino != null && !destino.isBlank()) ? destino.trim() : "-";
        this.pesoToneladas = Math.max(0, pesoToneladas);
        this.operador = (operador != null && !operador.isBlank()) ? operador.trim() : "SISTEMA";
        this.resumo = resumo != null ? resumo.trim() : "";
        sincronizarContadorId(this.idOperacao);
    }

    public static RegistroOperacao reconstruir(String idOperacao, LocalDateTime dataHora, String tipoOperacao,
                                               String idCarga, String origem, String destino, double pesoToneladas,
                                               String operador, String resumo) {
        return new RegistroOperacao(idOperacao, dataHora, tipoOperacao, idCarga, origem, destino,
                pesoToneladas, operador, resumo);
    }

    private static synchronized String gerarProximoId() {
        ++sequencialId;
        return String.format("OP-%04d", sequencialId);
    }

    private static synchronized void sincronizarContadorId(String idOp) {
        if (idOp != null && idOp.startsWith("OP-")) {
            try {
                int num = Integer.parseInt(idOp.substring(3).trim());
                if (num > sequencialId) {
                    sequencialId = num;
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public String getIdOperacao() {
        return idOperacao;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public String getDataHoraFormatada() {
        return dataHora.format(DATA_HORA_FMT);
    }

    public String getTipoOperacao() {
        return tipoOperacao;
    }

    public String getIdCarga() {
        return idCarga;
    }

    public String getOrigem() {
        return origem;
    }

    public String getDestino() {
        return destino;
    }

    public double getPesoToneladas() {
        return pesoToneladas;
    }

    public String getOperador() {
        return operador;
    }

    public String getResumo() {
        return resumo;
    }

    @Override
    public String toString() {
        return String.format("[%s] %s | %-20s | Carga: %s | %s -> %s (%.2f t) | %s | %s",
                getDataHoraFormatada(), idOperacao, tipoOperacao, idCarga,
                origem, destino, pesoToneladas, operador, resumo);
    }
}
