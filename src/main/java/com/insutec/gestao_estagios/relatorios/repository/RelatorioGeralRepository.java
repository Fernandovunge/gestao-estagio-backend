package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * As consultas do Relatório Geral de Acompanhamento. Todas sobre os estudantes da instituição (e do curso, se o âmbito o
 * tiver); as pendências e os estágios em curso são os de agora, o movimento é o de um período.
 */
@Repository
public class RelatorioGeralRepository {

    /** Os estudantes do âmbito ({@code e} = estudante): instituição e, se houver, curso. */
    private static final String DO_AMBITO = " e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint) ";

    public record DocumentoPendente(long estudanteId, Instant submetido) {
    }

    public record SemOrientador(Instant confirmado, boolean emCurso) {
    }

    /** {@code orientadorId} e {@code orientador} nulos num estágio sem orientador. */
    public record PorClassificar(Long orientadorId, String orientador, String estudante, Instant entregue) {
    }

    public record PedidoInterrupcao(String estudante, String entidade, Instant criado) {
    }

    public record EmCurso(long estagioId, long empresaId, String empresa) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioGeralRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Object[] args(Ambito a, Object... depois) {
        return Stream.concat(Stream.of(a.instituicaoId(), a.cursoId(), a.cursoId()), Stream.of(depois)).toArray();
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private int contar(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    public List<DocumentoPendente> documentosPorValidar(Ambito a) {
        return jdbc.query("select d.estudante_id, d.submetido_em from documento_estudante d join estudante e on e.usuario_id = d.estudante_id "
                        + "where d.estado = 'PENDENTE' and" + DO_AMBITO,
                (rs, i) -> new DocumentoPendente(rs.getLong(1), instante(rs.getTimestamp(2))), args(a));
    }

    /** Estágios em preparação ou em curso sem orientador. */
    public List<SemOrientador> semOrientador(Ambito a) {
        return jdbc.query("select s.confirmado_em, s.estado = 'EM_CURSO' from estagio s join estudante e on e.usuario_id = s.estudante_id "
                        + "where s.orientador_id is null and s.estado in ('EM_PREPARACAO', 'EM_CURSO') and" + DO_AMBITO,
                (rs, i) -> new SemOrientador(instante(rs.getTimestamp(1)), rs.getBoolean(2)), args(a));
    }

    /** Relatórios finais entregues, não devolvidos, de estágios concluídos com a avaliação por fechar (em curso ou reaberta). */
    public List<PorClassificar> relatoriosPorClassificar(Ambito a) {
        return jdbc.query("""
                select s.orientador_id, uo.nome_completo as orientador, u.nome_completo as estudante, r.entregue_em
                from relatorio_estagio r
                join avaliacao av on av.id = r.avaliacao_id
                join estagio s on s.id = av.estagio_id
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                left join usuario uo on uo.id = s.orientador_id
                where r.tipo = 'FINAL' and r.devolvido_em is null and av.estado in ('EM_CURSO', 'REABERTA') and s.estado = 'CONCLUIDO' and
                """ + DO_AMBITO + " order by r.entregue_em",
                (rs, i) -> new PorClassificar(rs.getObject(1, Long.class), rs.getString(2), rs.getString(3), instante(rs.getTimestamp(4))),
                args(a));
    }

    public List<PedidoInterrupcao> pedidosInterrupcao(Ambito a) {
        return jdbc.query("""
                select u.nome_completo, emp.nome, p.criado_em
                from pedido_interrupcao p
                join estagio s on s.id = p.estagio_id
                join estudante e on e.usuario_id = s.estudante_id
                join usuario u on u.id = e.usuario_id
                join empresa emp on emp.id = s.empresa_id
                where p.estado = 'ABERTO' and
                """ + DO_AMBITO,
                (rs, i) -> new PedidoInterrupcao(rs.getString(1), rs.getString(2), instante(rs.getTimestamp(3))), args(a));
    }

    /** Quando foi feito cada pedido de estágio externo por analisar. */
    public List<Instant> pedidosExternos(Ambito a) {
        return jdbc.query("select p.criado_em from pedido_estagio_externo p join estudante e on e.usuario_id = p.estudante_id "
                + "where p.estado = 'PENDENTE' and" + DO_AMBITO, (rs, i) -> instante(rs.getTimestamp(1)), args(a));
    }

    /** Candidaturas submetidas em [de, ate[. */
    public int candidaturas(Ambito a, Timestamp de, Timestamp ate) {
        return contar("select count(*) from candidatura c join estudante e on e.usuario_id = c.estudante_id where" + DO_AMBITO
                + "and c.submetida_em >= ? and c.submetida_em < ?", args(a, de, ate));
    }

    /** Estágios com o início (o efetivo, senão o previsto) entre os dois dias, inclusive. */
    public int iniciados(Ambito a, LocalDate de, LocalDate ate) {
        return contar("select count(*) from estagio s join estudante e on e.usuario_id = s.estudante_id where" + DO_AMBITO
                + "and coalesce(s.inicio_efetivo, s.data_inicio) between ? and ?", args(a, Date.valueOf(de), Date.valueOf(ate)));
    }

    /** Estágios com o evento (CONCLUIDO, INTERROMPIDO) no histórico em [de, ate[. */
    public int comEvento(Ambito a, String evento, Timestamp de, Timestamp ate) {
        return contar("""
                select count(distinct h.estagio_id) from estagio_historico h
                join estagio s on s.id = h.estagio_id join estudante e on e.usuario_id = s.estudante_id
                where""" + DO_AMBITO + "and h.evento = ? and h.criado_em >= ? and h.criado_em < ?", args(a, evento, de, ate));
    }

    /** Vagas publicadas em [de, ate[ para os cursos da instituição (ou o do âmbito) ou sem cursos-alvo, como nas Entidades. */
    public int vagasPublicadas(Ambito a, Timestamp de, Timestamp ate) {
        return contar("""
                select count(*) from vaga v
                where v.data_publicacao >= ? and v.data_publicacao < ? and v.estado <> 'RASCUNHO'
                  and (not exists (select 1 from vaga_curso_alvo x where x.vaga_id = v.id)
                       or exists (select 1 from vaga_curso_alvo x join curso c on c.id = x.curso_id
                                  where x.vaga_id = v.id and c.instituicao_id = ? and (?::bigint is null or x.curso_id = ?::bigint)))
                """, de, ate, a.instituicaoId(), a.cursoId(), a.cursoId());
    }

    public List<EmCurso> estagiosEmCurso(Ambito a) {
        return jdbc.query("""
                select s.id, s.empresa_id, emp.nome from estagio s
                join estudante e on e.usuario_id = s.estudante_id join empresa emp on emp.id = s.empresa_id
                where s.estado = 'EM_CURSO' and""" + DO_AMBITO,
                (rs, i) -> new EmCurso(rs.getLong(1), rs.getLong(2), rs.getString(3)), args(a));
    }

    /** Vagas publicadas (abertas) de cada uma destas empresas. */
    public Map<Long, Integer> vagasAbertas(Collection<Long> empresas) {
        return porId("select empresa_id, count(*) from vaga where estado = 'PUBLICADA' and empresa_id in (%s) group by empresa_id", empresas);
    }

    /** Registos do diário submetidos por validar de cada um destes estágios. */
    public Map<Long, Integer> registosPorValidar(Collection<Long> estagios) {
        return porId("select estagio_id, count(*) from registo_diario where estado = 'SUBMETIDO' and estagio_id in (%s) group by estagio_id",
                estagios);
    }

    private Map<Long, Integer> porId(String sql, Collection<Long> ids) {
        Map<Long, Integer> m = new HashMap<>();
        if (ids.isEmpty()) {
            return m;
        }
        jdbc.query(sql.formatted(ids.stream().map(String::valueOf).collect(Collectors.joining(","))),
                rs -> {
                    m.put(rs.getLong(1), rs.getInt(2));
                });
        return m;
    }
}
