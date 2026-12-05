package com.insutec.gestao_estagios.relatorios.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.HashSet;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * As consultas do relatório da empresa (spec 2026-12-04, secção 4.1) e da escolha dos destinatários do envio semanal.
 * Devolve as linhas como estão na base; os intervalos de tempo chegam já convertidos em instantes ({@code de} incluído,
 * {@code ate} excluído).
 */
@Repository
public class RelatorioEmpresaRepository {

    public record Empresa(String nome, String nif) {
    }

    /** As candidaturas por responder de uma vaga e a mais antiga. */
    public record CandidaturasPorResponder(String vaga, int total, Instant primeira) {
    }

    public record OfertaPorResponder(String estudante, String vaga, Instant prazo) {
    }

    /** {@code primeiro}: o registo mais antigo submetido; pode faltar. */
    public record DiarioPorValidar(String supervisor, int total, Instant primeiro) {
    }

    public record AtividadeComPrazo(long estagioId, String estado, LocalDate prazo) {
    }

    /** Uma vaga publicada e os números do funil (ofertas = candidaturas que chegaram a ser aprovadas). */
    public record VagaAberta(String titulo, String area, int lugares, int candidaturas, int entrevistas, int ofertas, int aceitacoes) {
    }

    /** Uma empresa a quem sai o relatório semanal e o responsável que o recebe. */
    public record DestinatarioSemanal(long empresaId, String nome, long responsavelId, String email) {
    }

    private final JdbcTemplate jdbc;

    public RelatorioEmpresaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Empresa> empresa(long empresaId) {
        return jdbc.query("select nome, nif from empresa where id = ?",
                (rs, i) -> new Empresa(rs.getString("nome"), rs.getString("nif")), empresaId).stream().findFirst();
    }

    public List<CandidaturasPorResponder> candidaturasPorResponder(long empresaId) {
        return jdbc.query("""
                select v.titulo, count(*) as n, min(c.submetida_em) as primeira
                from candidatura c join vaga v on v.id = c.vaga_id
                where v.empresa_id = ? and c.estado = 'SUBMETIDA'
                group by v.id, v.titulo order by min(c.submetida_em), v.titulo
                """, (rs, i) -> new CandidaturasPorResponder(rs.getString("titulo"), rs.getInt("n"),
                rs.getTimestamp("primeira").toInstant()), empresaId);
    }

    public List<OfertaPorResponder> ofertasPorResponder(long empresaId) {
        return jdbc.query("""
                select u.nome_completo, v.titulo, c.prazo_resposta
                from candidatura c join vaga v on v.id = c.vaga_id join usuario u on u.id = c.estudante_id
                where v.empresa_id = ? and c.estado = 'APROVADA' and c.prazo_resposta is not null
                order by c.prazo_resposta
                """, (rs, i) -> new OfertaPorResponder(rs.getString("nome_completo"), rs.getString("titulo"),
                rs.getTimestamp("prazo_resposta").toInstant()), empresaId);
    }

    /** Por supervisor. */
    public List<DiarioPorValidar> diarioPorValidar(long empresaId) {
        return jdbc.query("""
                select su.nome_completo, count(*) as n, min(r.submetido_em) as primeiro
                from registo_diario r join estagio e on e.id = r.estagio_id join usuario su on su.id = e.supervisor_id
                where e.empresa_id = ? and r.estado = 'SUBMETIDO'
                group by su.id, su.nome_completo order by min(r.submetido_em), su.nome_completo
                """, (rs, i) -> {
            Timestamp primeiro = rs.getTimestamp("primeiro");
            return new DiarioPorValidar(rs.getString("nome_completo"), rs.getInt("n"), primeiro == null ? null : primeiro.toInstant());
        }, empresaId);
    }

    /** As atividades destes estágios (sem as canceladas) com prazo até {@code ate}, inclusive. */
    public List<AtividadeComPrazo> atividadesComPrazoAte(List<Long> estagios, LocalDate ate) {
        if (estagios.isEmpty()) {
            return List.of();
        }
        List<Object> args = new ArrayList<>();
        args.add(Date.valueOf(ate));
        args.addAll(estagios);
        return jdbc.query("""
                select estagio_id, estado, prazo from atividade
                where estado <> 'CANCELADA' and prazo <= ? and estagio_id in (%s)
                """.formatted(marcas(estagios)), (rs, i) -> new AtividadeComPrazo(rs.getLong("estagio_id"), rs.getString("estado"),
                rs.getDate("prazo").toLocalDate()), args.toArray());
    }

    /** O início efetivo de cada um destes estágios que já começou. */
    public Map<Long, LocalDate> iniciosEfetivos(List<Long> estagios) {
        Map<Long, LocalDate> m = new HashMap<>();
        if (estagios.isEmpty()) {
            return m;
        }
        jdbc.query("select id, inicio_efetivo from estagio where id in (%s) and inicio_efetivo is not null".formatted(marcas(estagios)),
                rs -> {
                    m.put(rs.getLong("id"), rs.getDate("inicio_efetivo").toLocalDate());
                }, estagios.toArray());
        return m;
    }

    /** O início do ano letivo ativo que já começou em {@code dia}. */
    public Optional<LocalDate> inicioAnoLetivoAtivo(LocalDate dia) {
        return jdbc.queryForList("select inicio from ano_letivo where ativo and inicio <= ? order by inicio desc limit 1",
                Date.class, Date.valueOf(dia)).stream().findFirst().map(Date::toLocalDate);
    }

    public int candidaturasRecebidas(long empresaId, Instant de, Instant ate) {
        return contar("""
                select count(*) from candidatura c join vaga v on v.id = c.vaga_id
                where v.empresa_id = ? and c.submetida_em >= ? and c.submetida_em < ?
                """, empresaId, de, ate);
    }

    /** Estágios (não externos) com o início efetivo entre os dois dias, inclusive. */
    public int estagiosIniciados(long empresaId, LocalDate de, LocalDate ate) {
        Integer n = jdbc.queryForObject("""
                select count(*) from estagio where empresa_id = ? and not externo and inicio_efetivo between ? and ?
                """, Integer.class, empresaId, Date.valueOf(de), Date.valueOf(ate));
        return n == null ? 0 : n;
    }

    /** Estágios (não externos) com o evento {@code evento} (CONCLUIDO, INTERROMPIDO) no histórico. */
    public int estagiosComEvento(long empresaId, String evento, Instant de, Instant ate) {
        Integer n = jdbc.queryForObject("""
                select count(distinct h.estagio_id) from estagio_historico h join estagio e on e.id = h.estagio_id
                where e.empresa_id = ? and not e.externo and h.evento = ? and h.criado_em >= ? and h.criado_em < ?
                """, Integer.class, empresaId, evento, Timestamp.from(de), Timestamp.from(ate));
        return n == null ? 0 : n;
    }

    public int vagasPublicadas(long empresaId, Instant de, Instant ate) {
        return contar("select count(*) from vaga where empresa_id = ? and data_publicacao >= ? and data_publicacao < ?", empresaId, de, ate);
    }

    public int vagasEncerradas(long empresaId, Instant de, Instant ate) {
        return contar("select count(*) from vaga where empresa_id = ? and encerrada_em >= ? and encerrada_em < ?", empresaId, de, ate);
    }

    /** {@code area} nula sem área na vaga; {@code departamento}: o do plano de atividades, senão o setor do interno. */
    public record AreaEstagio(String vaga, String area, String departamento, LocalDate inicio, LocalDate fim) {
    }

    /** A vaga, a área e o departamento de cada um destes estágios, e as datas (início efetivo, senão o previsto). */
    public Map<Long, AreaEstagio> areas(Collection<Long> ids) {
        Map<Long, AreaEstagio> m = new HashMap<>();
        if (ids.isEmpty()) {
            return m;
        }
        jdbc.query("""
                select s.id, v.titulo, nullif(trim(v.area_formacao), '') as area, coalesce(nullif(trim(pe.departamento), ''), s.setor) as departamento,
                       coalesce(s.inicio_efetivo, s.data_inicio) as inicio, s.data_fim
                from estagio s left join vaga v on v.id = s.vaga_id left join plano_estagio pe on pe.estagio_id = s.id
                where s.id in (%s)
                """.formatted(ids.stream().map(String::valueOf).collect(Collectors.joining(","))), rs -> {
            Date inicio = rs.getDate("inicio");
            Date fim = rs.getDate("data_fim");
            m.put(rs.getLong("id"), new AreaEstagio(rs.getString("titulo"), rs.getString("area"), rs.getString("departamento"),
                    inicio == null ? null : inicio.toLocalDate(), fim == null ? null : fim.toLocalDate()));
        });
        return m;
    }

    /** Estágios (não externos) da empresa que terminaram (concluídos ou interrompidos) em [de, ate[. */
    public Set<Long> terminadosEntre(long empresaId, Instant de, Instant ate) {
        return new HashSet<>(jdbc.queryForList("""
                select distinct h.estagio_id from estagio_historico h join estagio e on e.id = h.estagio_id
                where e.empresa_id = ? and not e.externo and h.evento in ('CONCLUIDO', 'INTERROMPIDO') and h.criado_em >= ? and h.criado_em < ?
                """, Long.class, empresaId, Timestamp.from(de), Timestamp.from(ate)));
    }

    public List<VagaAberta> vagasAbertas(long empresaId) {
        return jdbc.query("""
                select v.titulo, v.area_formacao, v.numero_vagas,
                       count(c.id) as candidaturas,
                       count(en.candidatura_id) as entrevistas,
                       count(c.id) filter (where c.estado in ('APROVADA', 'CONFIRMADA', 'RECUSADA', 'EXPIRADA')
                           or exists (select 1 from historico_candidatura h where h.candidatura_id = c.id and h.estado_novo = 'APROVADA')) as ofertas,
                       count(c.id) filter (where c.estado = 'CONFIRMADA') as aceitacoes
                from vaga v
                left join candidatura c on c.vaga_id = v.id
                left join entrevista en on en.candidatura_id = c.id
                where v.empresa_id = ? and v.estado = 'PUBLICADA'
                group by v.id, v.titulo, v.area_formacao, v.numero_vagas order by v.titulo
                """, (rs, i) -> new VagaAberta(rs.getString("titulo"), rs.getString("area_formacao"), rs.getInt("numero_vagas"), rs.getInt("candidaturas"),
                rs.getInt("entrevistas"), rs.getInt("ofertas"), rs.getInt("aceitacoes")), empresaId);
    }

    /**
     * Empresas aprovadas e ativas, com o envio ligado e o responsável ativo, e com processos a decorrer: estágio em preparação
     * ou em curso, estágio concluído ou interrompido no intervalo, vaga publicada ou candidatura por responder.
     */
    public List<DestinatarioSemanal> empresasComProcessos(Instant de, Instant ate) {
        return jdbc.query("""
                select e.id, e.nome, u.id as responsavel, u.email from empresa e join usuario u on u.id = e.usuario_responsavel_id
                where e.estado_aprovacao = 'APROVADA' and e.conta_ativa and e.relatorio_semanal and u.conta_ativa
                  and (exists (select 1 from estagio s where s.empresa_id = e.id and not s.externo
                                 and s.estado in ('EM_PREPARACAO', 'EM_CURSO'))
                    or exists (select 1 from estagio_historico h join estagio s on s.id = h.estagio_id
                               where s.empresa_id = e.id and not s.externo and h.evento in ('CONCLUIDO', 'INTERROMPIDO')
                                 and h.criado_em >= ? and h.criado_em < ?)
                    or exists (select 1 from vaga v where v.empresa_id = e.id and v.estado = 'PUBLICADA')
                    or exists (select 1 from candidatura c join vaga v on v.id = c.vaga_id
                               where v.empresa_id = e.id and c.estado = 'SUBMETIDA'))
                order by e.id
                """, (rs, i) -> new DestinatarioSemanal(rs.getLong("id"), rs.getString("nome"), rs.getLong("responsavel"),
                rs.getString("email")), Timestamp.from(de), Timestamp.from(ate));
    }

    private int contar(String sql, long empresaId, Instant de, Instant ate) {
        Integer n = jdbc.queryForObject(sql, Integer.class, empresaId, Timestamp.from(de), Timestamp.from(ate));
        return n == null ? 0 : n;
    }

    private static String marcas(List<Long> ids) {
        return String.join(",", ids.stream().map(i -> "?").toList());
    }
}
