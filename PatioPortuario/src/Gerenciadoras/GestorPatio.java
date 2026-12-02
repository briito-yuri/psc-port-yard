package Gerenciadoras;

import Logs.CategoriaLog;
import Logs.LoggerPorto;
import Objects.Carga;
import Objects.Navio;
import Objects.NavioDespachado;
import Objects.RegistroOperacao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class GestorPatio {
    // hash map dos navios no porto
    private HashMap<String, Navio> naviosPorto = new HashMap<>();

    // hash map das cargas no porto (cais / patio de espera)
    private HashMap<String, Carga> cargaPorto = new HashMap<>();

    // historico persistido de navios despachados e operacoes de patio/estiva
    private final ArrayList<NavioDespachado> naviosDespachados = new ArrayList<>();
    private final ArrayList<RegistroOperacao> historicoOperacoes = new ArrayList<>();

    public boolean cadastrarNavio(String nome, double capacidadeTransporte) {
        return cadastrarNavio(nome, capacidadeTransporte, null, null);
    }

    public boolean cadastrarNavio(String nome, double capacidadeTransporte, String corCascoHex, String berco) {
        if (nome == null || nome.isBlank() || capacidadeTransporte <= 0) {
            LoggerPorto.alerta(
                    CategoriaLog.NAVIO,
                    "GestorPatio",
                    "Cadastro de navio recusado",
                    "Nome inválido ou capacidade <= 0 (nome: " + nome + ", capacidade: " + capacidadeTransporte + " t)"
            );
            return false;
        }
        if (corCascoHex != null && !Navio.isCorCascoPermitida(corCascoHex)) {
            LoggerPorto.seguranca(
                    CategoriaLog.NAVIO,
                    "GestorPatio",
                    "Cadastro de navio bloqueado (cor fora da paleta naval)",
                    "Navio: " + nome + " · Cor recusada: " + corCascoHex,
                    false
            );
            return false;
        }
        Navio novoNavio = new Navio(nome, capacidadeTransporte, corCascoHex, berco);
        naviosPorto.put(novoNavio.getIdNavio(), novoNavio);
        AuditoriaPorto.registrarEvento(
                "ATRACACAO",
                novoNavio.getIdNavio() + " (" + novoNavio.getNome() + ") atracado em " + novoNavio.getBerco(),
                0,
                novoNavio.getBerco()
        );
        LoggerPorto.operacao(
                CategoriaLog.NAVIO,
                "GestorPatio",
                "Navio cadastrado e atracado",
                String.format("%s (%s) · Capacidade: %.2f t (limite 90%%: %.2f t) · Cor: %s · Berço: %s",
                        novoNavio.getIdNavio(), novoNavio.getNome(), capacidadeTransporte,
                        AuditoriaPorto.limiteSeguroNavio(novoNavio), novoNavio.getCorCascoHex(), novoNavio.getBerco())
        );
        return true;
    }

    public boolean cadastrarCarga(String descricaoCarga, double pesoCarga, boolean isPerigosa) {
        return cadastrarCarga(descricaoCarga, pesoCarga, isPerigosa, null, null, null, "");
    }

    public boolean cadastrarCarga(String descricaoCarga, double pesoCarga, boolean isPerigosa,
                                  String corHex, String etiqueta) {
        return cadastrarCarga(descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta, null, "");
    }

    public boolean cadastrarCarga(String descricaoCarga, double pesoCarga, boolean isPerigosa,
                                  String corHex, String etiqueta,
                                  Double precoManualTonelada, String tickerCustomizado) {
        if (descricaoCarga == null || descricaoCarga.isBlank() || pesoCarga <= 0) {
            LoggerPorto.alerta(
                    CategoriaLog.CARGA,
                    "GestorPatio",
                    "Cadastro de carga recusado",
                    "Descrição vazia ou peso <= 0 (descrição: " + descricaoCarga + ", peso: " + pesoCarga + " t)"
            );
            return false;
        }
        Carga novaCarga = new Carga(descricaoCarga, pesoCarga, isPerigosa, corHex, etiqueta,
                precoManualTonelada, tickerCustomizado);
        cargaPorto.put(novaCarga.getIdCarga(), novaCarga);
        AuditoriaPorto.registrarEvento(
                "CADASTRO",
                novaCarga.getIdCarga() + " (" + novaCarga.getDescricaoCarga() + ") registrada no cais",
                0,
                String.format("%.2f t", pesoCarga)
        );
        LoggerPorto.operacao(
                CategoriaLog.CARGA,
                "GestorPatio",
                "Carga cadastrada no pátio",
                String.format("%s (%s) · Peso: %.2f t · IMO/Perigosa: %s · Commodity: %s%s",
                        novaCarga.getIdCarga(), novaCarga.getDescricaoCarga(), pesoCarga,
                        isPerigosa ? "Sim" : "Não", novaCarga.getCodigoCommodity(),
                        novaCarga.possuiPrecoManual()
                                ? String.format(" · Preço manual: R$ %.2f/t", novaCarga.getPrecoManualTonelada())
                                : "")
        );
        return true;
    }

    // Personalizacao dedicada do navio (tela 06 - Personalizacao do Navio)
    public boolean personalizarNavio(String idNavio, String novoNome, String novaCorCascoHex,
                                     String novaCorChamineHex, Boolean idVerticalPopa) {
        Navio navio = buscarNavio(idNavio);
        if (navio == null) {
            LoggerPorto.alerta(
                    CategoriaLog.PERSONALIZACAO,
                    "GestorPatio",
                    "Personalização de navio falhou",
                    "Navio não encontrado: " + idNavio
            );
            return false;
        }
        if (novaCorCascoHex != null && !Navio.isCorCascoPermitida(novaCorCascoHex)) {
            LoggerPorto.seguranca(
                    CategoriaLog.PERSONALIZACAO,
                    "GestorPatio",
                    "Personalização de navio bloqueada (cor fora da paleta naval)",
                    idNavio + " (" + navio.getNome() + ") · Cor proibida: " + novaCorCascoHex,
                    false
            );
            return false;
        }
        boolean ok = navio.personalizar(novoNome, novaCorCascoHex, novaCorChamineHex, idVerticalPopa);
        if (ok) {
            registrarOperacao(
                    RegistroOperacao.TIPO_PERSONALIZACAO_NAVIO,
                    "-",
                    navio.getIdNavio(),
                    navio.getIdNavio(),
                    0,
                    String.format("%s (%s) personalizado · Casco: %s · Chaminé: %s · ID popa: %s",
                            navio.getIdNavio(), navio.getNome(), navio.getCorCascoHex(),
                            navio.getCorChamineHex(), navio.isIdVerticalPopa() ? "Sim" : "Não")
            );
            LoggerPorto.operacao(
                    CategoriaLog.PERSONALIZACAO,
                    "GestorPatio",
                    "Navio personalizado",
                    String.format("%s (%s) · Casco: %s · Chaminé: %s · ID vertical popa: %s",
                            navio.getIdNavio(), navio.getNome(), navio.getCorCascoHex(),
                            navio.getCorChamineHex(), navio.isIdVerticalPopa() ? "Sim" : "Não")
            );
        }
        return ok;
    }

    // Personalizacao dedicada do conteiner no patio (tela 08 - Personalizacao do Conteiner)
    public boolean personalizarCargaPatio(String idCarga, String novaCorHex, String novaEtiqueta,
                                          Double novoPesoCarga, Boolean novaPerigosa) {
        Carga carga = buscarCargaPatio(idCarga);
        if (carga == null) {
            LoggerPorto.alerta(
                    CategoriaLog.PERSONALIZACAO,
                    "GestorPatio",
                    "Personalização de contêiner falhou",
                    "Carga não encontrada no pátio: " + idCarga
            );
            return false;
        }
        boolean alterado = false;
        boolean pesoAlterado = false;
        if (novoPesoCarga != null && novoPesoCarga > 0 && novoPesoCarga != carga.getPesoCarga()) {
            double antigo = carga.getPesoCarga();
            if (carga.setPesoCarga(novoPesoCarga)) {
                AuditoriaPorto.registrarEvento(
                        "AJUSTE",
                        String.format("Peso %s atualizado: %.2f -> %.2f t", idCarga, antigo, novoPesoCarga),
                        0,
                        "pátio"
                );
                registrarOperacao(
                        RegistroOperacao.TIPO_AJUSTE_PESO,
                        carga.getIdCarga(),
                        "PATIO",
                        "PATIO",
                        novoPesoCarga,
                        String.format("Peso %s (%s) ajustado: %.2f -> %.2f t",
                                idCarga, carga.getDescricaoCarga(), antigo, novoPesoCarga)
                );
                alterado = true;
                pesoAlterado = true;
            }
        }
        boolean visualAlterado = carga.personalizar(novaCorHex, novaEtiqueta, novaPerigosa);
        if (visualAlterado) {
            alterado = true;
        }
        if (visualAlterado || (alterado && !pesoAlterado)) {
            registrarOperacao(
                    RegistroOperacao.TIPO_PERSONALIZACAO_CARGA,
                    carga.getIdCarga(),
                    "PATIO",
                    "PATIO",
                    carga.getPesoCarga(),
                    String.format("%s (%s) personalizada · Cor: %s · Etiqueta: %s · IMO: %s",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getCorHex(),
                            carga.getEtiqueta(), carga.isPerigosa() ? "Sim" : "Não")
            );
        }
        if (alterado) {
            LoggerPorto.operacao(
                    CategoriaLog.PERSONALIZACAO,
                    "GestorPatio",
                    "Contêiner personalizado no pátio",
                    String.format("%s (%s) · Peso: %.2f t · Cor: %s · Etiqueta: %s · IMO: %s",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                            carga.getCorHex(), carga.getEtiqueta(), carga.isPerigosa() ? "Sim" : "Não")
            );
        }
        return alterado;
    }

    // Simulacao sem efeito colateral para preview tracejado no conves (tela 02)
    public boolean simularEmbarque(String idNavio, String idCarga) {
        Navio navio = buscarNavio(idNavio);
        Carga carga = buscarCargaPatio(idCarga);
        boolean aprovado = navio != null && carga != null && AuditoriaPorto.margemSeguranca(navio, carga);
        LoggerPorto.info(
                CategoriaLog.ESTIVA,
                "GestorPatio",
                "Simulação de embarque",
                idCarga + " -> " + idNavio + " · Resultado: "
                        + (aprovado ? "APROVADO (dentro da margem 90%)" : "RECUSADO (excede 90% ou inexistente)")
        );
        return aprovado;
    }

    // Simulacao sem efeito colateral para o guindaste de transbordo (tela 03)
    public boolean simularTransbordo(String idNavioOrigem, String idNavioDestino, String idCarga) {
        if (idNavioOrigem == null || idNavioDestino == null || idNavioOrigem.equals(idNavioDestino)) {
            LoggerPorto.info(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Simulação de transbordo",
                    idCarga + " (" + idNavioOrigem + " -> " + idNavioDestino + ") · Resultado: RECUSADO (origem/destino inválido)"
            );
            return false;
        }
        Navio origem = buscarNavio(idNavioOrigem);
        Navio destino = buscarNavio(idNavioDestino);
        if (origem == null || destino == null) {
            LoggerPorto.info(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Simulação de transbordo",
                    idCarga + " (" + idNavioOrigem + " -> " + idNavioDestino + ") · Resultado: RECUSADO (navio inexistente)"
            );
            return false;
        }
        Carga carga = origem.buscarCargaNavio(idCarga);
        boolean aprovado = carga != null && AuditoriaPorto.margemSeguranca(destino, carga);
        LoggerPorto.info(
                CategoriaLog.TRANSBORDO,
                "GestorPatio",
                "Simulação de transbordo",
                idCarga + " (" + idNavioOrigem + " -> " + idNavioDestino + ") · Resultado: "
                        + (aprovado ? "APROVADO (dentro da margem 90%)" : "RECUSADO (excede 90% ou carga ausente)")
        );
        return aprovado;
    }

    // verifica se da para carregar a carga no navio seguindo as regras de negócio e se as keys existem
    public boolean carregarCargaNavio(String idNavio, String idCarga) {
        if (idNavio == null || idCarga == null) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque recusado (parâmetros nulos)",
                    "Navio: " + idNavio + " · Carga: " + idCarga
            );
            return false;
        }
        if (naviosPorto.containsKey(idNavio) && cargaPorto.containsKey(idCarga)) {
            Navio navio = naviosPorto.get(idNavio);
            Carga carga = cargaPorto.get(idCarga);
            if (AuditoriaPorto.margemSeguranca(navio, carga)) {
                if (navio.adicionarCargaNavio(carga)) {
                    AuditoriaPorto.somarTransportadoPorto(carga);
                    cargaPorto.remove(idCarga);
                    AuditoriaPorto.registrarEvento(
                            "EMBARQUE",
                            carga.getIdCarga() + " (" + carga.getDescricaoCarga() + ") embarcada no " + idNavio,
                            carga.getPesoCarga(),
                            String.format("+%.2f t", carga.getPesoCarga())
                    );
                    registrarOperacao(
                            RegistroOperacao.TIPO_EMBARQUE,
                            carga.getIdCarga(),
                            "PATIO",
                            idNavio,
                            carga.getPesoCarga(),
                            String.format("%s (%s · %.2f t) embarcada em %s (%s)",
                                    carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                                    idNavio, navio.getNome())
                    );
                    LoggerPorto.sucesso(
                            CategoriaLog.ESTIVA,
                            "GestorPatio",
                            "Embarque de carga aprovado",
                            String.format("%s (%s · %.2f t) -> %s · Ocupação segura: %.2f / %.2f t (%.1f%%)",
                                    carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                                    idNavio, navio.pesoAtualNavio(), AuditoriaPorto.limiteSeguroNavio(navio),
                                    navio.percentualOcupacaoMargem(AuditoriaPorto.getMargemSegura()))
                    );
                    return true;
                }
            } else {
                String msgBloqueio = String.format("%s (%.2f t) recusada no %s (regra 90%%)",
                        carga.getIdCarga(), carga.getPesoCarga(), idNavio);
                AuditoriaPorto.registrarBloqueioMargem(msgBloqueio);
                registrarOperacao(
                        RegistroOperacao.TIPO_BLOQUEIO_90,
                        carga.getIdCarga(),
                        "PATIO",
                        idNavio,
                        carga.getPesoCarga(),
                        msgBloqueio
                );
            }
        } else {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque recusado (navio ou carga inexistente)",
                    "Navio: " + idNavio + " · Carga: " + idCarga
            );
        }
        return false;
    }

    /**
     * Embarque em lote atomico: valida TODAS as cargas no patio e a soma dos pesos contra a regra
     * de seguranca de 90% antes de embarcar qualquer carga (tudo ou nada — nunca embarca pela metade).
     */
    public boolean embarcarLoteCargas(String idNavio, List<String> idsCargas) {
        if (idNavio == null || idNavio.isBlank() || idsCargas == null || idsCargas.isEmpty()) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque em lote recusado (parâmetros inválidos)",
                    "Navio: " + idNavio + " · Qtd IDs informados: " + (idsCargas == null ? 0 : idsCargas.size())
            );
            return false;
        }

        Navio navio = naviosPorto.get(idNavio);
        if (navio == null) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque em lote recusado (navio inexistente)",
                    "Navio: " + idNavio
            );
            return false;
        }

        // Remove duplicados mantendo a ordem original de selecao
        Set<String> idsUnicos = new LinkedHashSet<>();
        for (String id : idsCargas) {
            if (id != null && !id.isBlank()) {
                idsUnicos.add(id.trim());
            }
        }
        if (idsUnicos.isEmpty()) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque em lote recusado (nenhum ID válido)",
                    "Navio: " + idNavio
            );
            return false;
        }

        // Verifica atomicamente que TODAS as cargas estao no patio e calcula a soma total do lote
        List<Carga> cargasLote = new ArrayList<>();
        List<String> ausentes = new ArrayList<>();
        double somaPeso = 0.0;
        for (String idCarga : idsUnicos) {
            Carga carga = cargaPorto.get(idCarga);
            if (carga == null) {
                ausentes.add(idCarga);
            } else {
                cargasLote.add(carga);
                somaPeso += carga.getPesoCarga();
            }
        }
        if (!ausentes.isEmpty()) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque em lote recusado (carga ausente no pátio)",
                    "Navio: " + idNavio + " · Ausentes no pátio: " + String.join(", ", ausentes)
            );
            return false;
        }

        // Valida atomicamente a regra de seguranca de 90% para a soma inteira do lote
        double pesoAtual = navio.pesoAtualNavio();
        double limiteSeguro = AuditoriaPorto.limiteSeguroNavio(navio);
        if (pesoAtual + somaPeso > limiteSeguro) {
            String listaIds = String.join(", ", idsUnicos);
            String msgBloqueio = String.format(
                    "Lote [%s] (%d carga(s) · %.2f t) recusado no %s (regra 90%% — limite %.2f t, atual %.2f t)",
                    listaIds, cargasLote.size(), somaPeso, idNavio, limiteSeguro, pesoAtual
            );
            AuditoriaPorto.registrarBloqueioMargem(msgBloqueio);
            registrarOperacao(
                    RegistroOperacao.TIPO_BLOQUEIO_90,
                    String.join(",", idsUnicos),
                    "PATIO",
                    idNavio,
                    somaPeso,
                    msgBloqueio
            );
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Embarque em lote bloqueado atomicamente (regra 90%)",
                    msgBloqueio
            );
            return false;
        }

        // Aprovado: embarca todas as cargas do lote atomicamente
        for (Carga carga : cargasLote) {
            navio.adicionarCargaNavio(carga);
            AuditoriaPorto.somarTransportadoPorto(carga);
            cargaPorto.remove(carga.getIdCarga());
            AuditoriaPorto.registrarEvento(
                    "EMBARQUE",
                    carga.getIdCarga() + " (" + carga.getDescricaoCarga() + ") embarcada em lote no " + idNavio,
                    carga.getPesoCarga(),
                    String.format("+%.2f t", carga.getPesoCarga())
            );
            registrarOperacao(
                    RegistroOperacao.TIPO_EMBARQUE,
                    carga.getIdCarga(),
                    "PATIO",
                    idNavio,
                    carga.getPesoCarga(),
                    String.format("%s (%s · %.2f t) embarcada em lote em %s (%s)",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                            idNavio, navio.getNome())
            );
        }

        LoggerPorto.sucesso(
                CategoriaLog.ESTIVA,
                "GestorPatio",
                "Embarque em lote atômico aprovado",
                String.format("%d carga(s) [%s] (%.2f t) -> %s (%s) · Ocupação segura: %.2f / %.2f t (%.1f%%)",
                        cargasLote.size(), String.join(", ", idsUnicos), somaPeso,
                        idNavio, navio.getNome(), navio.pesoAtualNavio(), limiteSeguro,
                        navio.percentualOcupacaoMargem(AuditoriaPorto.getMargemSegura()))
        );
        return true;
    }

    // retira uma carga do porao do navio e devolve para o patio de espera
    public boolean descarregarCargaNavio(String idNavio, String idCarga) {
        if (idNavio == null || idCarga == null || !naviosPorto.containsKey(idNavio)) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Descarga recusada (navio inexistente)",
                    "Navio: " + idNavio + " · Carga: " + idCarga
            );
            return false;
        }

        Navio navio = naviosPorto.get(idNavio);
        Carga carga = navio.buscarCargaNavio(idCarga);

        if (carga == null) {
            LoggerPorto.alerta(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Descarga recusada (carga não está no navio)",
                    "Navio: " + idNavio + " · Carga: " + idCarga
            );
            return false;
        }

        if (navio.removerCargaNavio(carga)) {
            AuditoriaPorto.subtrairTransportadoPorto(carga);
            cargaPorto.put(carga.getIdCarga(), carga);
            AuditoriaPorto.registrarEvento(
                    "ESTORNO",
                    carga.getIdCarga() + " (" + carga.getDescricaoCarga() + ") devolvida p/ pátio",
                    -carga.getPesoCarga(),
                    String.format("-%.2f t", carga.getPesoCarga())
            );
            registrarOperacao(
                    RegistroOperacao.TIPO_DESCARGA,
                    carga.getIdCarga(),
                    idNavio,
                    "PATIO",
                    carga.getPesoCarga(),
                    String.format("%s (%s · %.2f t) descarregada de %s para o pátio",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(), idNavio)
            );
            LoggerPorto.operacao(
                    CategoriaLog.ESTIVA,
                    "GestorPatio",
                    "Descarga / estorno para o pátio",
                    String.format("%s (%s · -%.2f t) retirada de %s -> Pátio de espera",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(), idNavio)
            );
            return true;
        }
        return false;
    }

    // transfere uma carga diretamente de um navio para outro (transbordo)
    public boolean transferirCargaNavio(String idNavioOrigem, String idNavioDestino, String idCarga) {
        if (idNavioOrigem == null || idNavioDestino == null || idCarga == null) {
            LoggerPorto.alerta(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Transbordo recusado (parâmetros nulos)",
                    "Origem: " + idNavioOrigem + " · Destino: " + idNavioDestino + " · Carga: " + idCarga
            );
            return false;
        }
        if (!naviosPorto.containsKey(idNavioOrigem) || !naviosPorto.containsKey(idNavioDestino)) {
            LoggerPorto.alerta(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Transbordo recusado (navio inexistente)",
                    "Origem: " + idNavioOrigem + " · Destino: " + idNavioDestino + " · Carga: " + idCarga
            );
            return false;
        }
        if (idNavioOrigem.equals(idNavioDestino)) {
            LoggerPorto.alerta(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Transbordo recusado (mesmo navio)",
                    "Origem e destino iguais: " + idNavioOrigem + " · Carga: " + idCarga
            );
            return false;
        }

        Navio navioOrigem = naviosPorto.get(idNavioOrigem);
        Navio navioDestino = naviosPorto.get(idNavioDestino);
        Carga carga = navioOrigem.buscarCargaNavio(idCarga);

        if (carga == null) {
            LoggerPorto.alerta(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Transbordo recusado (carga ausente na origem)",
                    "Carga: " + idCarga + " não localizada em " + idNavioOrigem
            );
            return false;
        }
        if (!AuditoriaPorto.margemSeguranca(navioDestino, carga)) {
            String msgBloqueio = String.format("Transbordo %s (%s -> %s) recusado (regra 90%%)",
                    carga.getIdCarga(), idNavioOrigem, idNavioDestino);
            AuditoriaPorto.registrarBloqueioMargem(msgBloqueio);
            registrarOperacao(
                    RegistroOperacao.TIPO_BLOQUEIO_90,
                    carga.getIdCarga(),
                    idNavioOrigem,
                    idNavioDestino,
                    carga.getPesoCarga(),
                    msgBloqueio
            );
            return false;
        }

        if (navioOrigem.removerCargaNavio(carga)) {
            navioDestino.adicionarCargaNavio(carga);
            AuditoriaPorto.registrarEvento(
                    "TRANSBORDO",
                    String.format("%s (%s · %.2f t) %s -> %s",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(), idNavioOrigem, idNavioDestino),
                    0,
                    "0,00 t"
            );
            registrarOperacao(
                    RegistroOperacao.TIPO_TRANSBORDO,
                    carga.getIdCarga(),
                    idNavioOrigem,
                    idNavioDestino,
                    carga.getPesoCarga(),
                    String.format("%s (%s · %.2f t) transbordada de %s para %s",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                            idNavioOrigem, idNavioDestino)
            );
            LoggerPorto.sucesso(
                    CategoriaLog.TRANSBORDO,
                    "GestorPatio",
                    "Transbordo entre navios aprovado",
                    String.format("%s (%s · %.2f t) · %s -> %s · Destino: %.2f / %.2f t",
                            carga.getIdCarga(), carga.getDescricaoCarga(), carga.getPesoCarga(),
                            idNavioOrigem, idNavioDestino,
                            navioDestino.pesoAtualNavio(), AuditoriaPorto.limiteSeguroNavio(navioDestino))
            );
            return true;
        }
        return false;
    }

    // libera o navio para zarpar do porto caso possua ao menos uma carga
    public boolean despacharNavio(String idNavio) {
        if (idNavio == null || !naviosPorto.containsKey(idNavio)) {
            LoggerPorto.alerta(
                    CategoriaLog.DESPACHO,
                    "GestorPatio",
                    "Despacho recusado (navio inexistente)",
                    "ID: " + idNavio
            );
            return false;
        }

        Navio navio = naviosPorto.get(idNavio);
        if (navio.quantidadeCargasNavio() == 0) {
            LoggerPorto.alerta(
                    CategoriaLog.DESPACHO,
                    "GestorPatio",
                    "Despacho bloqueado (navio vazio)",
                    idNavio + " (" + navio.getNome() + ") não possui cargas embarcadas"
            );
            return false;
        }

        double pesoDespachado = navio.pesoAtualNavio();
        int qtdCargas = navio.quantidadeCargasNavio();
        NavioDespachado registroDespacho = NavioDespachado.aPartirDeNavio(navio, LoggerPorto.getOperadorAtual());
        naviosDespachados.add(registroDespacho);
        naviosPorto.remove(idNavio);
        AuditoriaPorto.registrarNavioDespachado();
        AuditoriaPorto.registrarEvento(
                "DESPACHO",
                idNavio + " (" + navio.getNome() + ") zarpou com carga verificada",
                pesoDespachado,
                String.format("%.2f t", pesoDespachado)
        );
        registrarOperacao(
                RegistroOperacao.TIPO_DESPACHO,
                "-",
                idNavio + " (" + navio.getBerco() + ")",
                "MAR_ABERTO",
                pesoDespachado,
                String.format("%s (%s) despachado com %d carga(s) · %.2f t",
                        idNavio, navio.getNome(), qtdCargas, pesoDespachado)
        );
        LoggerPorto.sucesso(
                CategoriaLog.DESPACHO,
                "GestorPatio",
                "Navio despachado do porto",
                String.format("%s (%s) zarpou com %d carga(s) · Peso total: %.2f t",
                        idNavio, navio.getNome(), qtdCargas, pesoDespachado)
        );
        return true;
    }

    // atualiza o peso de uma carga que ainda esta aguardando no patio
    public boolean atualizarPesoCargaPatio(String idCarga, double novoPesoCarga) {
        if (idCarga == null || !cargaPorto.containsKey(idCarga) || novoPesoCarga <= 0) {
            LoggerPorto.alerta(
                    CategoriaLog.CARGA,
                    "GestorPatio",
                    "Ajuste de peso no pátio recusado",
                    "Carga: " + idCarga + " · Novo peso informado: " + novoPesoCarga + " t"
            );
            return false;
        }

        Carga carga = cargaPorto.get(idCarga);
        double antigo = carga.getPesoCarga();
        if (carga.setPesoCarga(novoPesoCarga)) {
            AuditoriaPorto.registrarEvento(
                    "AJUSTE",
                    String.format("Peso %s atualizado: %.2f -> %.2f t", idCarga, antigo, novoPesoCarga),
                    0,
                    "pátio"
            );
            registrarOperacao(
                    RegistroOperacao.TIPO_AJUSTE_PESO,
                    carga.getIdCarga(),
                    "PATIO",
                    "PATIO",
                    novoPesoCarga,
                    String.format("Peso %s (%s) ajustado: %.2f -> %.2f t",
                            idCarga, carga.getDescricaoCarga(), antigo, novoPesoCarga)
            );
            LoggerPorto.operacao(
                    CategoriaLog.CARGA,
                    "GestorPatio",
                    "Peso de carga ajustado no pátio",
                    String.format("%s (%s) · %.2f t -> %.2f t", idCarga, carga.getDescricaoCarga(), antigo, novoPesoCarga)
            );
            return true;
        }
        return false;
    }

    // remove uma carga do patio de espera
    public boolean removerCargaPatio(String idCarga) {
        if (idCarga == null || !cargaPorto.containsKey(idCarga)) {
            LoggerPorto.alerta(
                    CategoriaLog.CARGA,
                    "GestorPatio",
                    "Remoção de carga recusada",
                    "Carga não encontrada no pátio: " + idCarga
            );
            return false;
        }
        Carga removida = cargaPorto.remove(idCarga);
        AuditoriaPorto.registrarEvento(
                "REMOCAO",
                removida.getIdCarga() + " removida do pátio de espera",
                0,
                "removida"
        );
        registrarOperacao(
                RegistroOperacao.TIPO_REMOCAO,
                removida.getIdCarga(),
                "PATIO",
                "REMOVIDA",
                removida.getPesoCarga(),
                String.format("Carga %s (%s · %.2f t) removida do pátio de espera",
                        removida.getIdCarga(), removida.getDescricaoCarga(), removida.getPesoCarga())
        );
        LoggerPorto.operacao(
                CategoriaLog.CARGA,
                "GestorPatio",
                "Carga removida do pátio",
                String.format("%s (%s · %.2f t)", removida.getIdCarga(), removida.getDescricaoCarga(), removida.getPesoCarga())
        );
        return true;
    }

    // remove um navio vazio do porto (usado em CRUD quando o navio ainda nao possui cargas)
    public boolean removerNavioVazio(String idNavio) {
        if (idNavio == null || !naviosPorto.containsKey(idNavio)) {
            LoggerPorto.alerta(
                    CategoriaLog.NAVIO,
                    "GestorPatio",
                    "Remoção de navio recusada",
                    "Navio não encontrado: " + idNavio
            );
            return false;
        }
        Navio navio = naviosPorto.get(idNavio);
        if (navio.quantidadeCargasNavio() > 0) {
            LoggerPorto.alerta(
                    CategoriaLog.NAVIO,
                    "GestorPatio",
                    "Remoção de navio bloqueada (possui cargas)",
                    idNavio + " (" + navio.getNome() + ") ainda possui " + navio.quantidadeCargasNavio() + " carga(s) a bordo"
            );
            return false;
        }
        naviosPorto.remove(idNavio);
        AuditoriaPorto.registrarEvento(
                "REMOCAO",
                navio.getIdNavio() + " (" + navio.getNome() + ") removido do berço",
                0,
                "removido"
        );
        registrarOperacao(
                RegistroOperacao.TIPO_REMOCAO,
                "-",
                navio.getIdNavio(),
                "REMOVIDO",
                0,
                String.format("Navio vazio %s (%s) removido do %s",
                        navio.getIdNavio(), navio.getNome(), navio.getBerco())
        );
        LoggerPorto.operacao(
                CategoriaLog.NAVIO,
                "GestorPatio",
                "Navio vazio removido do berço",
                navio.getIdNavio() + " (" + navio.getNome() + ")"
        );
        return true;
    }

    // Restaura o estado completo do patio a partir da planilha .xlsx sem gerar duplicidade de IDs
    public void restaurarEstado(java.util.List<Navio> naviosCarregados, java.util.List<Carga> cargasPatioCarregadas) {
        naviosPorto.clear();
        cargaPorto.clear();
        naviosDespachados.clear();
        historicoOperacoes.clear();
        if (naviosCarregados != null) {
            for (Navio navio : naviosCarregados) {
                if (navio != null && navio.getIdNavio() != null) {
                    naviosPorto.put(navio.getIdNavio(), navio);
                }
            }
        }
        if (cargasPatioCarregadas != null) {
            for (Carga carga : cargasPatioCarregadas) {
                if (carga != null && carga.getIdCarga() != null) {
                    cargaPorto.put(carga.getIdCarga(), carga);
                }
            }
        }
        LoggerPorto.operacao(
                CategoriaLog.PERSISTENCIA_XLSX,
                "GestorPatio",
                "Estado do pátio restaurado em memória",
                String.format("Navios: %d · Cargas no pátio: %d · Total de cargas no terminal: %d",
                        naviosPorto.size(), cargaPorto.size(), listarTodasCargasDoTerminal().size())
        );
    }

    public List<NavioDespachado> getHistoricoNaviosDespachados() {
        return new ArrayList<>(naviosDespachados);
    }

    public void restaurarNaviosDespachados(List<NavioDespachado> despachadosCarregados) {
        naviosDespachados.clear();
        if (despachadosCarregados != null) {
            for (NavioDespachado item : despachadosCarregados) {
                if (item != null) {
                    naviosDespachados.add(item);
                }
            }
        }
    }

    public List<RegistroOperacao> getHistoricoOperacoes() {
        return new ArrayList<>(historicoOperacoes);
    }

    public void restaurarHistoricoOperacoes(List<RegistroOperacao> operacoesCarregadas) {
        historicoOperacoes.clear();
        if (operacoesCarregadas != null) {
            for (RegistroOperacao item : operacoesCarregadas) {
                if (item != null) {
                    historicoOperacoes.add(item);
                }
            }
        }
    }

    public RegistroOperacao registrarOperacao(String tipoOperacao, String idCarga, String origem,
                                              String destino, double pesoToneladas, String resumo) {
        RegistroOperacao registro = new RegistroOperacao(
                tipoOperacao,
                idCarga,
                origem,
                destino,
                pesoToneladas,
                LoggerPorto.getOperadorAtual(),
                resumo
        );
        historicoOperacoes.add(registro);
        return registro;
    }

    // busca um navio atracado pelo id
    public Navio buscarNavio(String idNavio) {
        if (idNavio == null) {
            return null;
        }
        return naviosPorto.get(idNavio);
    }

    // busca uma carga aguardando no patio pelo id
    public Carga buscarCargaPatio(String idCarga) {
        if (idCarga == null) {
            return null;
        }
        return cargaPorto.get(idCarga);
    }

    // verifica se uma carga esta aguardando no patio
    public boolean cargaEstaNoPatio(String idCarga) {
        if (idCarga == null) {
            return false;
        }
        return cargaPorto.containsKey(idCarga);
    }

    // retorna o navio em que a carga esta embarcada (ou null se nao estiver em nenhum)
    public Navio localizarNavioDaCarga(String idCarga) {
        if (idCarga == null) {
            return null;
        }
        for (Navio navio : naviosPorto.values()) {
            if (navio.buscarCargaNavio(idCarga) != null) {
                return navio;
            }
        }
        return null;
    }

    // retorna o peso disponivel seguro de um navio (ou -1 se o navio nao existir)
    public double capacidadeDisponivelNavio(String idNavio) {
        Navio navio = buscarNavio(idNavio);
        if (navio == null) {
            return -1;
        }
        return AuditoriaPorto.capacidadeDisponivelNavio(navio);
    }

    // calcula o peso total das cargas paradas no patio
    public double pesoTotalPatio() {
        double pesoTotal = 0;
        for (Carga carga : cargaPorto.values()) {
            pesoTotal += carga.getPesoCarga();
        }
        return pesoTotal;
    }

    // calcula o peso total atualmente embarcado nos navios atracados
    public double pesoTotalEmbarcadoAtivo() {
        double total = 0;
        for (Navio navio : naviosPorto.values()) {
            total += navio.pesoAtualNavio();
        }
        return total;
    }

    // soma do saldo livre seguro (90%) de todos os navios atracados
    public double capacidadeLivreTotalFrota() {
        double total = 0;
        for (Navio navio : naviosPorto.values()) {
            total += AuditoriaPorto.capacidadeDisponivelNavio(navio);
        }
        return total;
    }

    // retorna a lista de navios atracados no porto
    public ArrayList<Navio> listarNaviosPorto() {
        return listarNaviosOrdenados();
    }

    // retorna navios ordenados numericamente (NAV-1, NAV-2, NAV-3, NAV-4...)
    public ArrayList<Navio> listarNaviosOrdenados() {
        ArrayList<Navio> lista = new ArrayList<>(naviosPorto.values());
        lista.sort(Comparator.comparingInt(Navio::getNumeroSequencial));
        return lista;
    }

    // retorna a lista de cargas aguardando no patio
    public ArrayList<Carga> listarCargasPatio() {
        return new ArrayList<>(cargaPorto.values());
    }

    // retorna TODAS as cargas presentes no terminal (a bordo dos navios + no cais)
    public ArrayList<Carga> listarTodasCargasDoTerminal() {
        ArrayList<Carga> todas = new ArrayList<>();
        for (Navio navio : listarNaviosOrdenados()) {
            todas.addAll(navio.getCargasNavio());
        }
        todas.addAll(cargaPorto.values());
        return todas;
    }

    // retorna todas as cargas perigosas que estao aguardando no patio
    public ArrayList<Carga> listarCargasPerigosasPatio() {
        ArrayList<Carga> cargasPerigosas = new ArrayList<>();
        for (Carga carga : cargaPorto.values()) {
            if (carga.isPerigosa()) {
                cargasPerigosas.add(carga);
            }
        }
        return cargasPerigosas;
    }

    // retorna todas as cargas comuns no patio
    public ArrayList<Carga> listarCargasComunsPatio() {
        ArrayList<Carga> cargasComuns = new ArrayList<>();
        for (Carga carga : cargaPorto.values()) {
            if (!carga.isPerigosa()) {
                cargasComuns.add(carga);
            }
        }
        return cargasComuns;
    }

    // retorna cargas do patio elegiveis para embarque em um navio especifico (regra 90%)
    public ArrayList<Carga> listarCargasElegiveisParaNavio(String idNavio) {
        ArrayList<Carga> elegiveis = new ArrayList<>();
        Navio navio = buscarNavio(idNavio);
        if (navio == null) {
            return elegiveis;
        }
        for (Carga carga : cargaPorto.values()) {
            if (AuditoriaPorto.margemSeguranca(navio, carga)) {
                elegiveis.add(carga);
            }
        }
        return elegiveis;
    }

    public Set<String> exibirNaviosPorto() {
        return new HashMap<>(naviosPorto).keySet();
    }

    public Set<String> exibirCargaPorto() {
        return new HashMap<>(cargaPorto).keySet();
    }
}
