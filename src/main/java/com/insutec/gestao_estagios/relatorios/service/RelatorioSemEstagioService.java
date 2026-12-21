package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioSemEstagioRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioSemEstagioRepository.Situacao;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Os dados dos Estudantes sem Estágio: os do mapa em "Em busca" ou "A aguardar aprovação", só depois de começar a etapa
 * de Preparação dos estágios (sem essa etapa, desde o início do ano letivo), com o motivo, as candidaturas do ano e a
 * última atividade.
 */
@Component
public class RelatorioSemEstagioService {

    public static final String PEDIDO = "Pedido de estágio externo por aprovar";
    public static final String REJEITADOS = "Documentos rejeitados";
    public static final String POR_VALIDAR = "Documentos por validar";
    public static final String SEM_CANDIDATURAS = "Sem candidaturas";
    public static final String SEM_OFERTA = "Candidaturas sem oferta aceite";
    /** Por ordem de prioridade: vale o primeiro que se aplica. */
    public static final List<String> MOTIVOS = List.of(PEDIDO, REJEITADOS, POR_VALIDAR, SEM_CANDIDATURAS, SEM_OFERTA);

    /** {@code ultimaAtividade}: candidatura submetida, documento enviado ou pedido externo, o mais recente; nulo sem nenhum. */
    public record LinhaAlerta(String numero, String estudante, String curso, String motivo, int candidaturas, Instant ultimaAtividade) {
    }

    private final RelatorioMapaService mapa;
    private final RelatorioSemEstagioRepository repositorio;

    public RelatorioSemEstagioService(RelatorioMapaService mapa, RelatorioSemEstagioRepository repositorio) {
        this.mapa = mapa;
        this.repositorio = repositorio;
    }

    /** O dia a partir do qual há alertas: o dia a seguir ao fim das Candidaturas ou, sem essa etapa, o início do ano letivo. */
    public static LocalDate inicioAlertas(Ambito a) {
        return a.fimCandidaturas() != null ? a.fimCandidaturas().plusDays(1) : a.inicio();
    }

    @Transactional(readOnly = true)
    public List<LinhaAlerta> recolher(Ambito a) {
        if (Formatos.dia(a.emitidoEm()).isBefore(inicioAlertas(a))) {
            return List.of();
        }
        List<LinhaMapa> semEstagio = mapa.recolher(a).stream()
                .filter(l -> l.estado().equals(RelatorioMapaService.EM_BUSCA) || l.estado().equals(RelatorioMapaService.A_AGUARDAR)).toList();
        if (semEstagio.isEmpty()) {
            return List.of();
        }
        Map<Long, Situacao> situacoes = repositorio.situacoes(a);
        return semEstagio.stream().map(l -> {
            Situacao s = situacoes.get(l.estudanteId());
            String motivo = l.estado().equals(RelatorioMapaService.A_AGUARDAR) ? PEDIDO
                    : s.rejeitados() ? REJEITADOS
                    : s.porValidar() ? POR_VALIDAR
                    : s.candidaturas() == 0 ? SEM_CANDIDATURAS
                    : SEM_OFERTA;
            return new LinhaAlerta(l.numero(), l.estudante(), l.curso(), motivo, s.candidaturas(), s.ultima());
        }).toList();
    }
}
