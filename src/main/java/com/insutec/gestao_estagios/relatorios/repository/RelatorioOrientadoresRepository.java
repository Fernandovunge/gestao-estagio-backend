package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/**
 * As consultas do Relatório de Professores-Orientadores, sobre os estudantes da instituição (e do curso, se o âmbito o
 * tiver). Os relatórios finais por classificar vêm do {@link RelatorioGeralRepository}.
 */
@Repository
public class RelatorioOrientadoresRepository {

    private static final String DO_AMBITO = " e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint) ";

    /** {@code departamento} nulo sem departamento. */
    public record Orientador(long id, String nome, String departamento, boolean ativo) {
    }

    /** Um estágio do ano: {@code orientadorId} nulo sem orientador; {@code curso} nulo sem curso. */
    public record EstagioOrientado(Long orientadorId, String curso, String estado) {
    }

    public record HorarioPorConfirmar(long orientadorId, String orientador, String estudante, Instant confirmado) {
    }

    /** Uma avaliação fechada: quando o relatório final foi entregue e quando a avaliação fechou. */
    public record Classificacao(long orientadorId, Instant entregue, Instant fechada) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioOrientadoresRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Object[] args(Ambito a, Object... depois) {
        return Stream.concat(Stream.of(a.instituicaoId(), a.cursoId(), a.cursoId()), Stream.of(depois)).toArray();
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    /**
     * Os orientadores da instituição a listar: os ativos (só sem filtro de curso) e os que têm estágios do ano dos estudantes
     * do âmbito.
     */
    public List<Orientador> orientadores(Ambito a) {
        return jdbc.query("""
                select o.usuario_id, u.nome_completo, o.departamento, u.conta_ativa
                from orientador o join usuario u on u.id = o.usuario_id
                where u.instituicao_id = ?
                  and ((?::bigint is null and u.conta_ativa) or exists (
                        select 1 from estagio s join estudante e on e.usuario_id = s.estudante_id
                        where s.orientador_id = o.usuario_id and s.confirmado_em >= ? and s.confirmado_em < ? and""" + DO_AMBITO + "))",
                (rs, i) -> new Orientador(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBoolean(4)),
                Stream.concat(Stream.of(a.instituicaoId(), a.cursoId(), a.de(), a.ate()), Stream.of(args(a))).toArray());
    }

    /** Os estágios do ano: confirmados no ano letivo ou, confirmados antes, ainda em preparação ou em curso. */
    public List<EstagioOrientado> estagios(Ambito a) {
        return jdbc.query("""
                select s.orientador_id, c.nome, s.estado from estagio s
                join estudante e on e.usuario_id = s.estudante_id left join curso c on c.id = e.curso_id
                where s.confirmado_em < ? and (s.confirmado_em >= ? or s.estado in ('EM_PREPARACAO', 'EM_CURSO')) and""" + DO_AMBITO,
                (rs, i) -> new EstagioOrientado(rs.getObject(1, Long.class), rs.getString(2), rs.getString(3)),
                Stream.concat(Stream.of(a.ate(), a.de()), Stream.of(args(a))).toArray());
    }

    /** Estágios externos (com acompanhamento) em preparação ou em curso cujo horário o orientador ainda não confirmou. */
    public List<HorarioPorConfirmar> horariosPorConfirmar(Ambito a) {
        return jdbc.query("""
                select s.orientador_id, uo.nome_completo, u.nome_completo, s.confirmado_em from estagio s
                join estudante e on e.usuario_id = s.estudante_id join usuario u on u.id = e.usuario_id
                join usuario uo on uo.id = s.orientador_id
                where s.externo and not s.sem_acompanhamento and s.horario_confirmado_em is null
                  and s.estado in ('EM_PREPARACAO', 'EM_CURSO') and""" + DO_AMBITO,
                (rs, i) -> new HorarioPorConfirmar(rs.getLong(1), rs.getString(2), rs.getString(3), instante(rs.getTimestamp(4))), args(a));
    }

    /** As avaliações fechadas em [de, ate[ com o relatório final entregue, por orientador. */
    public List<Classificacao> classificacoes(Ambito a, Timestamp de, Timestamp ate) {
        return jdbc.query("""
                select s.orientador_id, r.entregue_em, av.fechada_em from avaliacao av
                join relatorio_estagio r on r.avaliacao_id = av.id and r.tipo = 'FINAL'
                join estagio s on s.id = av.estagio_id join estudante e on e.usuario_id = s.estudante_id
                where av.estado = 'FECHADA' and s.orientador_id is not null and av.fechada_em >= ? and av.fechada_em < ? and""" + DO_AMBITO,
                (rs, i) -> new Classificacao(rs.getLong(1), instante(rs.getTimestamp(2)), instante(rs.getTimestamp(3))),
                Stream.concat(Stream.of(de, ate), Stream.of(args(a))).toArray());
    }
}
