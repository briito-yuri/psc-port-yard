package Gerenciadoras;

import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;
import Objects.RegistroAuditoria;

import java.util.ArrayList;
import java.util.List;

public class AuditoriaPorto {
    private final static double margemSegura = 0.90;
    private static double transportadoPortoTotal;
    private static int naviosDespachadosTotal;
    private static double estornosDescargaTotal;
    private static int bloqueiosMargemTotal;
    private static final ArrayList<RegistroAuditoria> extratoAuditoria = new ArrayList<>();

    private AuditoriaPorto() {
    }

    public static double getMargemSegura() {
        return margemSegura;
    }

    // retorna o peso maximo permitido para o navio respeitando os 90%
    public static double limiteSeguroNavio(Navio navio) {
        if (navio == null) {
            return 0;
        }
        return navio.getCapacidadeTransporte() * margemSegura;
    }

    // retorna quanto de peso ainda cabe no navio dentro da margem de seguranca
    public static double capacidadeDisponivelNavio(Navio navio) {
        if (navio == null) {
            return 0;
        }
        return limiteSeguroNavio(navio) - navio.pesoAtualNavio();
    }

    public static boolean margemSeguranca(Navio navio, Carga carga) {
        if (navio == null || carga == null) {
            return false;
        }
        return (navio.pesoAtualNavio() + carga.getPesoCarga()) <= limiteSeguroNavio(navio);
    }

    protected static boolean somarTransportadoPorto(Carga carga) {
        if (carga == null || carga.getPesoCarga() <= 0) {
            return false;
        }
        transportadoPortoTotal += carga.getPesoCarga();
        return true;
    }

    // estorna o peso do total global caso uma carga seja descarregada de volta pro patio
    protected static boolean subtrairTransportadoPorto(Carga carga) {
        if (carga == null || carga.getPesoCarga() <= 0) {
            return false;
        }
        transportadoPortoTotal -= carga.getPesoCarga();
        estornosDescargaTotal += carga.getPesoCarga();
        if (transportadoPortoTotal < 0) {
            transportadoPortoTotal = 0;
        }
        return true;
    }

    protected static boolean registrarNavioDespachado() {
        naviosDespachadosTotal++;
        return true;
    }

    protected static void registrarBloqueioMargem(String operacao) {
        bloqueiosMargemTotal++;
        registrarEvento("BLOQUEIO", operacao, 0, "recusado");
        LoggerPorto.alerta(
                CategoriaLog.AUDITORIA,
                "AuditoriaPorto",
                "Bloqueio de segurança — Regra dos 90%",
                operacao + " · Bloqueios acumulados: " + bloqueiosMargemTotal
        );
    }

    protected static void registrarEvento(String evento, String operacao, double deltaToneladas, String deltaTexto) {
        extratoAuditoria.add(0, new RegistroAuditoria(evento, operacao, deltaToneladas, deltaTexto));
    }

    public static void registrarEventoSistema(String evento, String operacao, String deltaTexto) {
        registrarEvento(evento, operacao, 0, deltaTexto != null ? deltaTexto : "-");
    }

    public static void restaurarEstado(double transportadoTotal, int naviosDespachados,
                                       double estornosTotal, int bloqueiosTotal,
                                       List<RegistroAuditoria> extratoCarregado) {
        transportadoPortoTotal = Math.max(0, transportadoTotal);
        naviosDespachadosTotal = Math.max(0, naviosDespachados);
        estornosDescargaTotal = Math.max(0, estornosTotal);
        bloqueiosMargemTotal = Math.max(0, bloqueiosTotal);
        extratoAuditoria.clear();
        if (extratoCarregado != null) {
            extratoAuditoria.addAll(extratoCarregado);
        }
        LoggerPorto.info(
                CategoriaLog.AUDITORIA,
                "AuditoriaPorto",
                "Estado de auditoria restaurado",
                String.format("Transportado: %.2f t · Despachados: %d · Estornos: %.2f t · Bloqueios 90%%: %d · Registros: %d",
                        transportadoPortoTotal, naviosDespachadosTotal, estornosDescargaTotal,
                        bloqueiosMargemTotal, extratoAuditoria.size())
        );
    }

    public static void limparEstado() {
        transportadoPortoTotal = 0;
        naviosDespachadosTotal = 0;
        estornosDescargaTotal = 0;
        bloqueiosMargemTotal = 0;
        extratoAuditoria.clear();
        LoggerPorto.info(
                CategoriaLog.AUDITORIA,
                "AuditoriaPorto",
                "Estado de auditoria limpo em memória",
                "Contadores e extrato de auditoria reiniciados"
        );
    }

    public static List<RegistroAuditoria> getExtratoAuditoria() {
        return new ArrayList<>(extratoAuditoria);
    }

    public static double getTransportadoPortoTotal() {
        return transportadoPortoTotal;
    }

    public static int getNaviosDespachadosTotal() {
        return naviosDespachadosTotal;
    }

    public static double getEstornosDescargaTotal() {
        return estornosDescargaTotal;
    }

    public static int getBloqueiosMargemTotal() {
        return bloqueiosMargemTotal;
    }
}
