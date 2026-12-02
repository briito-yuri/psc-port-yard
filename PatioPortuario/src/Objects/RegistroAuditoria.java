package Objects;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class RegistroAuditoria {
    private static final DateTimeFormatter HORA_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATA_HORA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final LocalDateTime dataHora;
    private final String evento;
    private final String operacao;
    private final double deltaToneladas;
    private final String deltaTexto;

    public RegistroAuditoria(String evento, String operacao, double deltaToneladas, String deltaTexto) {
        this(LocalDateTime.now(), evento, operacao, deltaToneladas, deltaTexto);
    }

    public RegistroAuditoria(LocalDateTime dataHora, String evento, String operacao,
                             double deltaToneladas, String deltaTexto) {
        this.dataHora = dataHora != null ? dataHora : LocalDateTime.now();
        this.evento = evento;
        this.operacao = operacao;
        this.deltaToneladas = deltaToneladas;
        this.deltaTexto = deltaTexto;
    }

    public static RegistroAuditoria reconstruir(LocalDateTime dataHora, String evento, String operacao,
                                                double deltaToneladas, String deltaTexto) {
        return new RegistroAuditoria(dataHora, evento, operacao, deltaToneladas, deltaTexto);
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public String getHoraFormatada() {
        return dataHora.format(HORA_FMT);
    }

    public String getDataHoraFormatada() {
        return dataHora.format(DATA_HORA_FMT);
    }

    public String getEvento() {
        return evento;
    }

    public String getOperacao() {
        return operacao;
    }

    public double getDeltaToneladas() {
        return deltaToneladas;
    }

    public String getDeltaTexto() {
        return deltaTexto;
    }

    @Override
    public String toString() {
        return String.format("[%s] %-10s | %-46s | %s", getHoraFormatada(), evento, operacao, deltaTexto);
    }
}
