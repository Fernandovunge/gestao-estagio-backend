package com.insutec.gestao_estagios.relatorios.repository;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

/**
 * As consultas do Relatório de Estudantes: as situações que pedem acompanhamento, sobre os estudantes da instituição (e do
 * curso, se o âmbito o tiver). As datas de instantes vêm já no dia de Luanda.
 */
@Repository
public class RelatorioEstudantesRepository {

    private static final String DO_AMBITO = " e.instituicao_id = ? and (?::bigint is null or e.curso_id = ?::bigint) ";
    private static final String ALUNO = "u.nome_completo, e.numero_estudante, c.nome as curso";
    private static final String JUNTA_ALUNO = " join usuario u on u.id = e.usuario_id left join curso c on c.id = e.curso_id ";

    /** {@code curso} nulo sem curso; {@code inicio}: o efetivo, senão o previsto. */
    public record EstagioAluno(long estagioId, String estudante, String numero, String curso, LocalDate inicio) {
    }

    /** {@code n} casos de um estudante, desde {@code desde}. */
    public record Contagem(String estudante, String numero, String curso, int n, LocalDate desde) {
    }

    private static final RowMapper<Contagem> CONTAGEM = (rs, i) -> new Contagem(rs.getString("nome_completo"), rs.getString("numero_estudante"),
            rs.getString("curso"), rs.getInt("n"), rs.getDate("desde").toLocalDate());

    private final JdbcTemplate jdbc;

    public RelatorioEstudantesRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Object[] args(Ambito a, Object... depois) {
        return Stream.concat(Stream.of(a.instituicaoId(), a.cursoId(), a.cursoId()), Stream.of(depois)).toArray();
    }

    /** Os estágios em curso com acompanhamento (para a assiduidade). */
    public List<EstagioAluno> emCursoComAcompanhamento(Ambito a) {
        return jdbc.query("select s.id, " + ALUNO + ", coalesce(s.inicio_efetivo, s.data_inicio) as inicio "
                        + "from estagio s join estudante e on e.usuario_id = s.estudante_id" + JUNTA_ALUNO
                        + "where s.estado = 'EM_CURSO' and not s.sem_acompanhamento and" + DO_AMBITO,
                (rs, i) -> new EstagioAluno(rs.getLong("id"), rs.getString("nome_completo"), rs.getString("numero_estudante"),
                        rs.getString("curso"), rs.getDate("inicio").toLocalDate()), args(a));
    }

    /** Por estudante com estágio em curso: as atividades com prazo antes de {@code hoje} por submeter, em execução ou não entregues. */
    public List<Contagem> atividadesForaDoPrazo(Ambito a, LocalDate hoje) {
        return jdbc.query("select " + ALUNO + ", count(*) as n, min(t.prazo) as desde "
                + "from atividade t join estagio s on s.id = t.estagio_id join estudante e on e.usuario_id = s.estudante_id" + JUNTA_ALUNO
                + "where s.estado = 'EM_CURSO' and t.prazo < ? and t.estado in ('POR_SUBMETER', 'EM_EXECUCAO', 'NAO_ENTREGUE') and" + DO_AMBITO
                + "group by e.usuario_id, u.nome_completo, e.numero_estudante, c.nome", CONTAGEM, Stream.concat(Stream.of(Date.valueOf(hoje)),
                Stream.of(args(a))).toArray());
    }

    /** Por estudante: os documentos rejeitados, desde o envio mais antigo. */
    public List<Contagem> documentosRejeitados(Ambito a) {
        return jdbc.query("select " + ALUNO + ", count(*) as n, (min(d.submetido_em) at time zone 'Africa/Luanda')::date as desde "
                + "from documento_estudante d join estudante e on e.usuario_id = d.estudante_id" + JUNTA_ALUNO
                + "where d.estado = 'REJEITADO' and" + DO_AMBITO
                + "group by e.usuario_id, u.nome_completo, e.numero_estudante, c.nome", CONTAGEM, args(a));
    }

    /** Estágios interrompidos entre os dois dias, inclusive. */
    public List<Contagem> interrompidos(Ambito a, LocalDate de, LocalDate ate) {
        return jdbc.query("select " + ALUNO + ", 1 as n, s.interrompido_em as desde "
                + "from estagio s join estudante e on e.usuario_id = s.estudante_id" + JUNTA_ALUNO
                + "where s.estado = 'INTERROMPIDO' and s.interrompido_em between ? and ? and" + DO_AMBITO, CONTAGEM,
                Stream.concat(Stream.of(Date.valueOf(de), Date.valueOf(ate)), Stream.of(args(a))).toArray());
    }

    /** Estudantes com {@code minimo} ou mais candidaturas do ano letivo recusadas, desde a recusa mais recente. */
    public List<Contagem> recusas(Ambito a, int minimo) {
        return jdbc.query("select " + ALUNO + ", count(*) as n, (max(x.atualizada_em) at time zone 'Africa/Luanda')::date as desde "
                + "from candidatura x join estudante e on e.usuario_id = x.estudante_id" + JUNTA_ALUNO
                + "where x.estado = 'RECUSADA' and x.submetida_em >= ? and x.submetida_em < ? and" + DO_AMBITO
                + "group by e.usuario_id, u.nome_completo, e.numero_estudante, c.nome having count(*) >= ?", CONTAGEM,
                Stream.of(Stream.of(a.de(), a.ate()), Stream.of(args(a)), Stream.<Object>of(minimo)).flatMap(x -> x).toArray());
    }
}
