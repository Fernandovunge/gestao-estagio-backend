package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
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

    private record Situacao(int candidaturas, boolean rejeitados, boolean porValidar, Instant ultima) {
    }

    private static final String SQL = """
            select e.usuario_id,
                   (select count(*) from candidatura c where c.estudante_id = e.usuario_id
                      and c.submetida_em >= ? and c.submetida_em < ?) as candidaturas,
                   exists (select 1 from documento_estudante d where d.estudante_id = e.usuario_id and d.estado = 'REJEITADO') as rejeitados,
                   exists (select 1 from documento_estudante d where d.estudante_id = e.usuario_id and d.estado = 'PENDENTE') as por_validar,
                   greatest((select max(c.submetida_em) from candidatura c where c.estudante_id = e.usuario_id),
                            (select max(d.submetido_em) from documento_estudante d where d.estudante_id = e.usuario_id),
                            (select max(p.criado_em) from pedido_estagio_externo p where p.estudante_id = e.usuario_id)) as ultima
            from estudante e
            where e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint)
            """;

    private final RelatorioMapaService mapa;
    private final JdbcTemplate jdbc;

    public RelatorioSemEstagioService(RelatorioMapaService mapa, JdbcTemplate jdbc) {
        this.mapa = mapa;
        this.jdbc = jdbc;
    }

    /** O dia a partir do qual há alertas: o início da Preparação ou, sem essa etapa, o início do ano letivo. */
    public static LocalDate inicioAlertas(Ambito a) {
        return a.inicioPreparacao() != null ? a.inicioPreparacao() : a.inicio();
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
        Map<Long, Situacao> situacoes = new HashMap<>();
        jdbc.query(SQL, rs -> {
            Timestamp ultima = rs.getTimestamp("ultima");
            situacoes.put(rs.getLong("usuario_id"), new Situacao(rs.getInt("candidaturas"), rs.getBoolean("rejeitados"),
                    rs.getBoolean("por_validar"), ultima == null ? null : ultima.toInstant()));
        }, a.de(), a.ate(), a.instituicaoId(), a.cursoId(), a.cursoId());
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
