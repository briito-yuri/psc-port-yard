package Objects;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Entidade de historico para navios despachados (que ja zarparam do porto).
 * Persistida na aba Navios_Despachados de PatioPortuario.xlsx.
 */
public class NavioDespachado {
    private static final DateTimeFormatter DATA_HORA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final String idNavio;
    private final String nome;
    private final String berco;
    private final double capacidadeTransporte;
    private final double pesoDespachado;
    private final int quantidadeCargas;
    private final String cargasResumo;
    private final String operador;
    private final LocalDateTime dataHoraDespacho;

    public NavioDespachado(String idNavio, String nome, String berco, double capacidadeTransporte,
                           double pesoDespachado, int quantidadeCargas, String cargasResumo, String operador) {
        this(idNavio, nome, berco, capacidadeTransporte, pesoDespachado, quantidadeCargas,
                cargasResumo, operador, LocalDateTime.now());
    }

    public NavioDespachado(String idNavio, String nome, String berco, double capacidadeTransporte,
                           double pesoDespachado, int quantidadeCargas, String cargasResumo,
                           String operador, LocalDateTime dataHoraDespacho) {
        this.idNavio = idNavio != null ? idNavio.trim() : "";
        this.nome = nome != null ? nome.trim() : "";
        this.berco = berco != null ? berco.trim() : "";
        this.capacidadeTransporte = Math.max(0, capacidadeTransporte);
        this.pesoDespachado = Math.max(0, pesoDespachado);
        this.quantidadeCargas = Math.max(0, quantidadeCargas);
        this.cargasResumo = cargasResumo != null ? cargasResumo.trim() : "";
        this.operador = (operador != null && !operador.isBlank()) ? operador.trim() : "SISTEMA";
        this.dataHoraDespacho = dataHoraDespacho != null ? dataHoraDespacho : LocalDateTime.now();
    }

    public static NavioDespachado reconstruir(String idNavio, String nome, String berco, double capacidadeTransporte,
                                              double pesoDespachado, int quantidadeCargas, String cargasResumo,
                                              String operador, LocalDateTime dataHoraDespacho) {
        return new NavioDespachado(idNavio, nome, berco, capacidadeTransporte, pesoDespachado,
                quantidadeCargas, cargasResumo, operador, dataHoraDespacho);
    }

    public static NavioDespachado aPartirDeNavio(Navio navio, String operador) {
        if (navio == null) {
            throw new IllegalArgumentException("Navio nao pode ser nulo ao registrar despacho.");
        }
        String resumo = navio.getCargasNavio().stream()
                .map(c -> String.format(Locale.US, "%s:%s(%.2ft)", c.getIdCarga(), c.getDescricaoCarga(), c.getPesoCarga()))
                .collect(Collectors.joining("; "));
        return new NavioDespachado(
                navio.getIdNavio(),
                navio.getNome(),
                navio.getBerco(),
                navio.getCapacidadeTransporte(),
                navio.pesoAtualNavio(),
                navio.quantidadeCargasNavio(),
                resumo,
                operador,
                LocalDateTime.now()
        );
    }

    public String getIdNavio() {
        return idNavio;
    }

    public String getNome() {
        return nome;
    }

    public String getBerco() {
        return berco;
    }

    public double getCapacidadeTransporte() {
        return capacidadeTransporte;
    }

    public double getPesoDespachado() {
        return pesoDespachado;
    }

    public int getQuantidadeCargas() {
        return quantidadeCargas;
    }

    public String getCargasResumo() {
        return cargasResumo;
    }

    public String getOperador() {
        return operador;
    }

    public LocalDateTime getDataHoraDespacho() {
        return dataHoraDespacho;
    }

    public String getDataHoraFormatada() {
        return dataHoraDespacho.format(DATA_HORA_FMT);
    }

    @Override
    public String toString() {
        return String.format("%s - %s [%s] | %.2f / %.2f t (%d cargas) | Operador: %s | %s",
                idNavio, nome, berco, pesoDespachado, capacidadeTransporte,
                quantidadeCargas, operador, getDataHoraFormatada());
    }
}
