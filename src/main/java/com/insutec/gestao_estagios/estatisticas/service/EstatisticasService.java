package com.insutec.gestao_estagios.estatisticas.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.AnoResumo;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.Empresas;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.Funil;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.Horas;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.InterrupcoesPorOrigem;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.Notas;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.PorCurso;
import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse.Resumo;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Números de um ano letivo, calculados no momento sobre as datas do ano (dias de Luanda), sem migração.
 * Cada bloco é uma consulta agregada; uma procura (candidatura ou pedido externo) e um estágio contam no ano
 * em cujo período foram submetidos/confirmados.
 */
@Service
public class EstatisticasService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    /**
     * Quem procurou estágio no período (candidatura ou pedido externo não cancelado), com a primeira data,
     * e o primeiro estágio confirmado no período <b>depois dessa procura</b> (um estágio anterior — ex.: interrompido —
     * não conta, nem dá dias negativos). Parâmetros: de, ate, de, ate, instituição, ate.
     */
    private static final String PROCURA = """
            with procura as (
                select e.usuario_id as estudante, e.curso_id as curso, min(p.quando) as primeira
                from estudante e
                join (select estudante_id, submetida_em as quando from candidatura
                      where submetida_em >= ? and submetida_em < ?
                      union all
                      select estudante_id, criado_em from pedido_estagio_externo
                      where estado <> 'CANCELADO' and criado_em >= ? and criado_em < ?) p on p.estudante_id = e.usuario_id
                where e.instituicao_id = ?
                group by e.usuario_id, e.curso_id
            ), linhas as (
                select p.curso, p.estudante, case when c.confirmado is not null then p.estudante end as colocado,
                       (c.confirmado at time zone 'Africa/Luanda')::date - (p.primeira at time zone 'Africa/Luanda')::date as dias
                from procura p
                left join lateral (select min(s.confirmado_em) as confirmado from estagio s
                                   where s.estudante_id = p.estudante and s.confirmado_em >= p.primeira
                                     and s.confirmado_em < ?) c on true
            )
            """;

    private static final String COLOCACAO = """
            select count(*) as procuraram, count(colocado) as colocados,
                   percentile_cont(0.5) within group (order by dias) filter (where dias is not null) as dias
            from linhas
            """;

    /** Estágios confirmados no período, de estudantes da instituição. Parâmetros: instituição, de, ate. */
    private static final String ESTAGIOS_DO_ANO = """
            from estagio s join estudante e on e.usuario_id = s.estudante_id
            where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
            """;

    private final JdbcTemplate jdbc;
    private final AnoLetivoRepository anos;
    private final ContaService contaService;
    private final com.insutec.gestao_estagios.painel.repository.ConsultasPainel consultasPainel;

    /** As empresas do painel que passaram para as Estatísticas (o mesmo topo de 5). */
    private static final int TOPO = 5;

    public EstatisticasService(JdbcTemplate jdbc, AnoLetivoRepository anos, ContaService contaService,
                               com.insutec.gestao_estagios.painel.repository.ConsultasPainel consultasPainel) {
        this.consultasPainel = consultasPainel;
        this.jdbc = jdbc;
        this.anos = anos;
        this.contaService = contaService;
    }

    @Transactional(readOnly = true)
    public EstatisticasAnoResponse doAno(Long anoLetivoId, Authentication autor) {
        Long instituicao = contaService.instituicaoDoAutor(autor).getId();
        AnoLetivo ano = anoLetivoId == null
                ? anos.findByInstituicao_IdAndAtivoTrue(instituicao).orElse(null)
                : anos.findByIdAndInstituicao_Id(anoLetivoId, instituicao)
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Ano letivo não encontrado."));
        if (ano == null) return vazio();

        Periodo p = new Periodo(instituicao,
                Timestamp.from(ano.getInicio().atStartOfDay(LUANDA).toInstant()),
                Timestamp.from(ano.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant()));

        Colocacao total = jdbc.queryForObject(PROCURA + COLOCACAO, (rs, i) -> colocacao(rs), p.procura());
        Map<Long, Colocacao> porCurso = new HashMap<>();
        jdbc.query(PROCURA + COLOCACAO.replace("from linhas", "from linhas where curso is not null group by curso")
                        .replace("select count(*)", "select curso, count(*)"),
                rs -> { porCurso.put(rs.getLong("curso"), colocacao(rs)); }, p.procura());

        long interrupcoes = contar("select count(*) " + ESTAGIOS_DO_ANO + " and s.estado = 'INTERROMPIDO'", p.estagios());
        long estagiosDoAno = contar("select count(*) " + ESTAGIOS_DO_ANO, p.estagios());
        Map<Long, Long> interrupcoesPorCurso = new HashMap<>();
        jdbc.query("select e.curso_id, count(*) " + ESTAGIOS_DO_ANO + " and s.estado = 'INTERROMPIDO' and e.curso_id is not null group by e.curso_id",
                rs -> { interrupcoesPorCurso.put(rs.getLong(1), rs.getLong(2)); }, p.estagios());

        Map<Long, Double> notaPorCurso = new HashMap<>();
        jdbc.query("select e.curso_id, avg(a.nota_final) " + ESTAGIOS_DO_ANO.replace("where", "join avaliacao a on a.estagio_id = s.id where")
                        + " and a.estado = 'FECHADA' and e.curso_id is not null group by e.curso_id",
                rs -> { notaPorCurso.put(rs.getLong(1), umaCasa((Number) rs.getObject(2))); }, p.estagios());
        NotasComMedia notas = notas(p);

        // Cursos ativos e, de anos passados, os desativados entretanto que têm dados no período.
        List<PorCurso> cursos = jdbc.query("select id, nome, ativo from curso where instituicao_id = ? order by nome",
                (rs, i) -> {
                    long id = rs.getLong("id");
                    if (!rs.getBoolean("ativo") && !porCurso.containsKey(id) && !interrupcoesPorCurso.containsKey(id)
                            && !notaPorCurso.containsKey(id)) return null;
                    Colocacao c = porCurso.getOrDefault(id, Colocacao.ZERO);
                    return new PorCurso(id, rs.getString("nome"), c.procuraram(), c.colocados(),
                            pct(c.colocados(), c.procuraram()), c.dias(), notaPorCurso.get(id), interrupcoesPorCurso.getOrDefault(id, 0L));
                }, instituicao).stream().filter(java.util.Objects::nonNull).toList();

        Resumo resumo = new Resumo(total.procuraram(), total.colocados(), pct(total.colocados(), total.procuraram()),
                total.dias(), notas.media(), interrupcoes, pct(interrupcoes, estagiosDoAno));

        // As empresas do ano (vindas do «Hoje»), com as mesmas consultas do painel e o período deste ano.
        var de = ano.getInicio().atStartOfDay(LUANDA).toInstant();
        var ate = ano.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant();
        var porEmpresa = consultasPainel.estudantesPorEmpresa(instituicao, de, ate);
        var resto = porEmpresa.subList(Math.min(TOPO, porEmpresa.size()), porEmpresa.size());
        return new EstatisticasAnoResponse(new AnoResumo(ano.getId(), ano.getDesignacao(), ano.getInicio(), ano.getFim()),
                resumo, cursos, funil(p), empresas(p), notas.notas(), horas(p), interrupcoesPorOrigem(p),
                List.copyOf(porEmpresa.subList(0, Math.min(TOPO, porEmpresa.size()))), resto.size(),
                resto.stream().mapToLong(com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaEstudantes::estudantes).sum(),
                consultasPainel.melhorDesempenho(instituicao, de, ate, TOPO));
    }

    /**
     * Candidaturas submetidas no período e até onde chegaram (pelo histórico ou pelo estado atual). Cada nível conta
     * também as que passaram aos seguintes, para o funil nunca subir.
     */
    private Funil funil(Periodo p) {
        String chegou = "(c.estado in (%1$s) or exists (select 1 from historico_candidatura h where h.candidatura_id = c.id and h.estado_novo in (%1$s)))";
        String sql = "select count(*) as submetidas"
                + ", count(*) filter (where " + chegou.formatted("'EM_ENTREVISTA', 'APROVADA', 'CONFIRMADA'") + ") as entrevista"
                + ", count(*) filter (where " + chegou.formatted("'APROVADA', 'CONFIRMADA'") + ") as oferta"
                + ", count(*) filter (where " + chegou.formatted("'CONFIRMADA'") + ") as confirmadas"
                + " from candidatura c join estudante e on e.usuario_id = c.estudante_id"
                + " where e.instituicao_id = ? and c.submetida_em >= ? and c.submetida_em < ?";
        long externos = contar("""
                select count(*) from pedido_estagio_externo x join estudante e on e.usuario_id = x.estudante_id
                where e.instituicao_id = ? and x.estado = 'APROVADO' and x.criado_em >= ? and x.criado_em < ?
                """, p.estagios());
        long internos = contar("select count(*) " + ESTAGIOS_DO_ANO + " and s.interno", p.estagios());
        return jdbc.queryForObject(sql, (rs, i) -> new Funil(rs.getLong("submetidas"), rs.getLong("entrevista"),
                rs.getLong("oferta"), rs.getLong("confirmadas"), externos, internos), p.estagios());
    }

    /** Empresas dos estágios do ano: o total e as 10 com mais estagiários (desempate pelo nome). */
    private Empresas empresas(Periodo p) {
        long total = contar("select count(distinct s.empresa_id) " + ESTAGIOS_DO_ANO, p.estagios());
        List<EstatisticasAnoResponse.EmpresaTop> top = jdbc.query("""
                select s.empresa_id, em.nome, em.estado_aprovacao = 'EXTERNA' as externa,
                       em.estado_aprovacao = 'INTERNA' as interna, count(*) as estagiarios,
                       avg(a.nota_final) filter (where a.estado = 'FECHADA') as nota
                from estagio s join estudante e on e.usuario_id = s.estudante_id
                join empresa em on em.id = s.empresa_id
                left join avaliacao a on a.estagio_id = s.id
                where e.instituicao_id = ? and s.confirmado_em >= ? and s.confirmado_em < ?
                group by s.empresa_id, em.nome, em.estado_aprovacao
                order by count(*) desc, em.nome
                limit 10
                """, (rs, i) -> new EstatisticasAnoResponse.EmpresaTop(rs.getLong("empresa_id"), rs.getString("nome"),
                rs.getBoolean("externa"), rs.getLong("estagiarios"), umaCasa((Number) rs.getObject("nota")),
                rs.getBoolean("interna")), p.estagios());
        return new Empresas(total, top);
    }

    private record NotasComMedia(Notas notas, Double media) {}

    /** Avaliações fechadas dos estágios do ano: aprovados, média e distribuição em seis intervalos. */
    private NotasComMedia notas(Periodo p) {
        String sql = "select count(*) as concluidos, count(*) filter (where a.resultado = 'APROVADO') as aprovados,"
                + " avg(a.nota_final) as media,"
                + " count(*) filter (where floor(a.nota_final) < 10) as b0,"
                + " count(*) filter (where floor(a.nota_final) between 10 and 11) as b1,"
                + " count(*) filter (where floor(a.nota_final) between 12 and 13) as b2,"
                + " count(*) filter (where floor(a.nota_final) between 14 and 15) as b3,"
                + " count(*) filter (where floor(a.nota_final) between 16 and 17) as b4,"
                + " count(*) filter (where floor(a.nota_final) >= 18) as b5,"
                + " count(*) filter (where floor(a.nota_final) between 10 and 13) as f1,"
                + " count(*) filter (where floor(a.nota_final) between 14 and 16) as f2,"
                + " count(*) filter (where floor(a.nota_final) >= 17) as f3 "
                + ESTAGIOS_DO_ANO.replace("where", "join avaliacao a on a.estagio_id = s.id where") + " and a.estado = 'FECHADA'";
        return jdbc.queryForObject(sql, (rs, i) -> {
            long concluidos = rs.getLong("concluidos");
            List<EstatisticasAnoResponse.Intervalo> distribuicao = List.of(
                    new EstatisticasAnoResponse.Intervalo(0, 9.9, rs.getLong("b0")),
                    new EstatisticasAnoResponse.Intervalo(10, 11.9, rs.getLong("b1")),
                    new EstatisticasAnoResponse.Intervalo(12, 13.9, rs.getLong("b2")),
                    new EstatisticasAnoResponse.Intervalo(14, 15.9, rs.getLong("b3")),
                    new EstatisticasAnoResponse.Intervalo(16, 17.9, rs.getLong("b4")),
                    new EstatisticasAnoResponse.Intervalo(18, 20, rs.getLong("b5")));
            long aprovados = rs.getLong("aprovados");
            List<Long> faixas = List.of(rs.getLong("b0"), rs.getLong("f1"), rs.getLong("f2"), rs.getLong("f3"));
            return new NotasComMedia(new Notas(concluidos, aprovados, pct(aprovados, concluidos), distribuicao, faixas),
                    umaCasa((Number) rs.getObject("media")));
        }, p.estagios());
    }

    /** Horas das avaliações fechadas e registos diários dos estágios do ano. */
    private Horas horas(Periodo p) {
        String daAvaliacao = ESTAGIOS_DO_ANO.replace("where", "join avaliacao a on a.estagio_id = s.id where") + " and a.estado = 'FECHADA'";
        Number mediana = jdbc.queryForObject("select percentile_cont(0.5) within group (order by a.horas_validadas) " + daAvaliacao,
                Number.class, p.estagios());
        long abaixo80 = contar("select count(*) " + daAvaliacao + " and a.horas_validadas < 80", p.estagios());
        String dosRegistos = ESTAGIOS_DO_ANO.replace("where", "join registo_diario r on r.estagio_id = s.id where");
        long registos = contar("select count(*) " + dosRegistos, p.estagios());
        long devolvidos = contar("select count(*) " + dosRegistos + " and r.estado = 'DEVOLVIDO'", p.estagios());
        return new Horas(umaCasa(mediana), abaixo80, registos, devolvidos, pct(devolvidos, registos));
    }

    /**
     * Estágios do ano interrompidos, pela origem do último pedido aceite: estudante; empresa ou supervisor (empresa);
     * os restantes, ou sem pedido (a coordenação interrompeu por iniciativa própria), contam como coordenação.
     */
    private InterrupcoesPorOrigem interrupcoesPorOrigem(Periodo p) {
        Map<String, Long> porOrigem = new HashMap<>();
        jdbc.query("select coalesce((select pi.origem from pedido_interrupcao pi where pi.estagio_id = s.id and pi.estado = 'ACEITE'"
                        + " order by pi.criado_em desc limit 1), 'COORDENACAO') as origem, count(*) "
                        + ESTAGIOS_DO_ANO + " and s.estado = 'INTERROMPIDO' group by 1",
                rs -> { porOrigem.merge(grupo(rs.getString(1)), rs.getLong(2), Long::sum); }, p.estagios());
        return new InterrupcoesPorOrigem(porOrigem.getOrDefault("estudante", 0L), porOrigem.getOrDefault("empresa", 0L),
                porOrigem.getOrDefault("coordenacao", 0L));
    }

    private static String grupo(String origem) {
        return switch (origem) {
            case "ESTUDANTE" -> "estudante";
            case "EMPRESA", "SUPERVISOR" -> "empresa";
            default -> "coordenacao";
        };
    }

    /** Arredonda a 1 casa decimal (null fica null). */
    static Double umaCasa(Number v) {
        return v == null ? null : Math.round(v.doubleValue() * 10) / 10.0;
    }

    private record Periodo(Long instituicao, Timestamp de, Timestamp ate) {
        Object[] procura() {
            return new Object[] {de, ate, de, ate, instituicao, ate};
        }

        Object[] estagios() {
            return new Object[] {instituicao, de, ate};
        }
    }

    private record Colocacao(long procuraram, long colocados, Integer dias) {
        static final Colocacao ZERO = new Colocacao(0, 0, null);
    }

    private static Colocacao colocacao(ResultSet rs) throws SQLException {
        Number dias = (Number) rs.getObject("dias");
        return new Colocacao(rs.getLong("procuraram"), rs.getLong("colocados"), dias == null ? null : (int) Math.round(dias.doubleValue()));
    }

    private long contar(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    /** Percentagem com 1 casa decimal, ou null sem total. */
    static Double pct(long parte, long total) {
        return total == 0 ? null : Math.round(parte * 1000.0 / total) / 10.0;
    }

    private static Funil funilVazio() {
        return new Funil(0, 0, 0, 0, 0, 0);
    }

    private static Notas notasVazias() {
        return new Notas(0, 0, null, List.of(), List.of(0L, 0L, 0L, 0L));
    }

    private static Horas horasVazias() {
        return new Horas(null, 0, 0, 0, null);
    }

    private static EstatisticasAnoResponse vazio() {
        return new EstatisticasAnoResponse(null, new Resumo(0, 0, null, null, null, 0, null), List.of(), funilVazio(),
                new Empresas(0, List.of()), notasVazias(), horasVazias(), new InterrupcoesPorOrigem(0, 0, 0),
                List.of(), 0, 0, List.of());
    }
}
