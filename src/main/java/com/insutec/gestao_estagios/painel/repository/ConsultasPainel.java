package com.insutec.gestao_estagios.painel.repository;

import com.insutec.gestao_estagios.painel.dto.EmpresaPainelResponse;
import java.util.ArrayList;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.service.FaseEstudante;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaEstudantes;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EmpresaNota;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EstagiosPorTipo;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.OrientadorCarga;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Contagens agregadas do painel da coordenação: uma consulta por número, nunca uma por estudante.
 * {@code de} e {@code ate} (exclusivo) limitam ao ano letivo; null = sem limite.
 */
@Repository
public class ConsultasPainel {

    private static final String ESTADOS_DA_ETAPA = """
            (com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.SUBMETIDA,
             com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.EM_ENTREVISTA,
             com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.APROVADA,
             com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.CONFIRMADA)""";
    private static final String NO_PERIODO = " and c.submetidaEm >= :de and c.submetidaEm < :ate";
    /** Sem ano letivo: sem limites (um parâmetro nulo não tem tipo para o PostgreSQL). */
    private static final Instant SEMPRE_DE = Instant.EPOCH;
    private static final Instant SEMPRE_ATE = Instant.parse("9999-01-01T00:00:00Z");

    private final EntityManager em;

    public ConsultasPainel(EntityManager em) {
        this.em = em;
    }

    public record Curso(Long id, String nome) {
    }

    public List<Curso> cursosAtivos(Long instituicaoId) {
        return em.createQuery("""
                        select new com.insutec.gestao_estagios.painel.repository.ConsultasPainel$Curso(c.id, c.nome)
                        from Curso c where c.instituicao.id = :i and c.ativo = true order by c.nome""", Curso.class)
                .setParameter("i", instituicaoId).getResultList();
    }

    public long empresas() {
        return em.createQuery("""
                select count(e) from Empresa e
                where e.estadoAprovacao not in (com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.EXTERNA, com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.INTERNA)""",
                Long.class).getSingleResult();
    }

    public long empresasAprovadas() {
        return em.createQuery("""
                select count(e) from Empresa e
                where e.estadoAprovacao = com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.APROVADA""",
                Long.class).getSingleResult();
    }

    public Map<EstadoCandidatura, Long> candidaturasPorEstado(Long instituicaoId, Instant de, Instant ate) {
        TypedQuery<Object[]> q = em.createQuery(
                "select c.estado, count(c) from Candidatura c where c.estudante.instituicao.id = :i"
                        + NO_PERIODO + " group by c.estado", Object[].class);
        Map<EstadoCandidatura, Long> r = new HashMap<>();
        periodo(q, instituicaoId, de, ate).getResultList().forEach(l -> r.put((EstadoCandidatura) l[0], (Long) l[1]));
        return r;
    }

    public Map<Long, Long> candidaturasPorCurso(Long instituicaoId, Instant de, Instant ate) {
        return porCurso(periodo(em.createQuery(
                "select c.estudante.curso.id, count(c) from Candidatura c where c.estudante.instituicao.id = :i"
                        + " and c.estado in " + ESTADOS_DA_ETAPA + NO_PERIODO
                        + " group by c.estudante.curso.id", Object[].class), instituicaoId, de, ate));
    }

    public long documentosPorEstado(Long instituicaoId, EstadoDocumento estado) {
        return em.createQuery("""
                        select count(d) from DocumentoEstudante d
                        where d.tipoDocumento.instituicao.id = :i and d.estado = :estado""", Long.class)
                .setParameter("i", instituicaoId).setParameter("estado", estado).getSingleResult();
    }

    public long estagiosSemOrientador(Long instituicaoId) {
        return em.createQuery("""
                        select count(s) from Estagio s
                        where s.estudante.instituicao.id = :i and s.orientador is null
                          and s.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO,
                                           com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO)""", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
    }

    /** Pedidos de interrupção por responder, dos estudantes da instituição. */
    public long pedidosInterrupcao(Long instituicaoId) {
        return em.createQuery("""
                        select count(p) from PedidoInterrupcao p
                        where p.estagio.estudante.instituicao.id = :i
                          and p.estado = com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO""", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
    }

    public Map<Long, Long> estudantesAtivosPorCurso(Long instituicaoId) {
        return porCurso(em.createQuery("""
                        select e.curso.id, count(e) from Estudante e
                        where e.instituicao.id = :i and e.usuario.contaAtiva = true and e.curso is not null
                        group by e.curso.id""", Object[].class).setParameter("i", instituicaoId));
    }

    /**
     * "Apto a candidatar-se" (mesma regra de DocumentacaoService.situacao): tem, em PENDENTE ou VALIDADO,
     * um documento de cada tipo obrigatório e ativo <b>que se aplica à sua fase</b> — rejeitados não contam.
     * Condição sobre o estudante {@code e} (e a sua conta {@code u}, que tem de estar ativa).
     */
    private static final String APTO = """
            u.conta_ativa and e.curso_id is not null
              and not exists (
                  select 1 from tipo_documento t
                  where t.instituicao_id = e.instituicao_id and t.ativo and t.obrigatorio
                    and %s
                    and not exists (select 1 from documento_estudante d
                                    where d.estudante_id = e.usuario_id and d.tipo_documento_id = t.id
                                      and d.estado in ('PENDENTE', 'VALIDADO')))
            """.formatted(AplicaA.sqlAplica("t.aplica_a", FaseEstudante.SQL_FASE));

    public Map<Long, Long> aptosPorCurso(Long instituicaoId) {
        String sql = "select e.curso_id, count(*) from estudante e join usuario u on u.id = e.usuario_id"
                + " where e.instituicao_id = :i and " + APTO + " group by e.curso_id";
        Map<Long, Long> r = new HashMap<>();
        for (Object linha : em.createNativeQuery(sql).setParameter("i", instituicaoId).getResultList()) {
            Object[] l = (Object[]) linha;
            r.put(((Number) l[0]).longValue(), ((Number) l[1]).longValue());
        }
        return r;
    }

    /** Os estudantes aptos da instituição ou, com {@code cursoId}, de um curso (a lista que o número "Aptos" abre). */
    public List<Long> aptos(Long instituicaoId, Long cursoId) {
        String sql = "select e.usuario_id from estudante e join usuario u on u.id = e.usuario_id"
                + " where e.instituicao_id = :i and " + APTO + (cursoId == null ? "" : " and e.curso_id = :c");
        var q = em.createNativeQuery(sql).setParameter("i", instituicaoId);
        if (cursoId != null) {
            q.setParameter("c", cursoId);
        }
        List<?> linhas = q.getResultList();
        return linhas.stream().map(l -> ((Number) l).longValue()).toList();
    }

    /**
     * Os estudantes do ano: conta ativa, curso definido e sem um estágio já concluído num ano anterior (criado antes de
     * :de) — esses já fizeram o estágio e saem do painel do ano (como no relatório Mapa).
     */
    public static final String DO_ANO = """
            u.conta_ativa and e.curso_id is not null
              and not exists (select 1 from estagio s0 where s0.estudante_id = e.usuario_id and s0.estado = 'CONCLUIDO'
                              and s0.criado_em < :de)
            """;

    /** O estágio do ano de {@code s}: não interrompido e criado em [:de, :ate[ ou ainda em preparação ou em curso. */
    public static final String ESTAGIO_DO_ANO =
            "s.estado <> 'INTERROMPIDO' and ((s.criado_em >= :de and s.criado_em < :ate) or s.estado in ('EM_PREPARACAO', 'EM_CURSO'))";

    /**
     * "Com estágio" (painel E4): um estudante do ano ({@link #DO_ANO}) com o seu estágio do ano ({@link #ESTAGIO_DO_ANO}),
     * mesmo que confirmado antes do início do ano. Condição sobre o estudante {@code e} e a sua conta {@code u}; a mesma
     * na contagem e na lista.
     */
    public static final String COM_ESTAGIO = DO_ANO
            + " and exists (select 1 from estagio s where s.estudante_id = e.usuario_id and " + ESTAGIO_DO_ANO + ")";

    /** Os estudantes com estágio no período (a lista que o número "Com estágio" abre). */
    public List<Long> comEstagio(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(COM_ESTAGIO, instituicaoId, cursoId, de, ate);
    }

    /**
     * Quantos estudantes tiveram estágio (não interrompido) criado no período, mesmo os que já não têm a conta ativa
     * nem curso: para comparar anos, porque as contas de quem já terminou o curso podem ter sido desativadas.
     */
    public long estudantesComEstagioEmQualquerConta(Long instituicaoId, Instant de, Instant ate) {
        return ((Number) nativa("""
                select count(distinct s.estudante_id) from estagio s join estudante e on e.usuario_id = s.estudante_id
                where e.instituicao_id = :i and s.estado <> 'INTERROMPIDO' and s.criado_em >= :de and s.criado_em < :ate
                """, instituicaoId, de, ate).getSingleResult()).longValue();
    }

    /** Tem alguma candidatura em aberto (SUBMETIDA, EM_ENTREVISTA ou APROVADA: {@code EstadoCandidatura.ATIVOS}). */
    public static final String EM_ABERTO = "exists (select 1 from candidatura c where c.estudante_id = e.usuario_id and c.estado in ("
            + com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.ATIVOS.stream().map(x -> "'" + x.name() + "'").sorted()
                    .collect(java.util.stream.Collectors.joining(", ")) + "))";

    /** Os estudantes do ano ({@link #DO_ANO}): o total da barra do percurso e da colocação por curso. */
    public List<Long> doAno(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(DO_ANO, instituicaoId, cursoId, de, ate);
    }

    /** Percurso: sem estágio no período e sem candidaturas em aberto. */
    public List<Long> semCandidatura(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(DO_ANO + " and not (" + COM_ESTAGIO + ") and not " + EM_ABERTO,
                instituicaoId, cursoId, de, ate);
    }

    /** Percurso: sem estágio no período, com alguma candidatura em aberto. */
    public List<Long> aCandidatar(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(DO_ANO + " and not (" + COM_ESTAGIO + ") and " + EM_ABERTO,
                instituicaoId, cursoId, de, ate);
    }

    /**
     * Onde estão os estudantes do ano ({@link #DO_ANO}): cada um conta pelo seu estágio do ano ({@link #ESTAGIO_DO_ANO};
     * há no máximo um não interrompido por estudante) ou, sem ele, por ter ou não candidaturas em aberto.
     * As mesmas condições que {@link #semCandidatura}, {@link #aCandidatar} e o filtro {@code ultimo} dos estágios.
     */
    public com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Percurso percurso(Long instituicaoId, Instant de, Instant ate) {
        Object[] l = (Object[]) nativa("""
                with ultimo as (
                    select distinct on (s.estudante_id) s.estudante_id, s.id, s.estado from estagio s
                    where %2$s
                    order by s.estudante_id, s.criado_em desc, s.id desc)
                select
                  count(*) filter (where ul.id is null and not %1$s),
                  count(*) filter (where ul.id is null and %1$s),
                  count(*) filter (where ul.estado = 'EM_PREPARACAO'),
                  count(*) filter (where ul.estado = 'EM_CURSO'),
                  count(*) filter (where ul.estado = 'CONCLUIDO' and not exists
                      (select 1 from avaliacao a where a.estagio_id = ul.id and a.estado = 'FECHADA')),
                  count(*) filter (where ul.estado = 'CONCLUIDO' and exists
                      (select 1 from avaliacao a where a.estagio_id = ul.id and a.estado = 'FECHADA'))
                from estudante e join usuario u on u.id = e.usuario_id
                left join ultimo ul on ul.estudante_id = e.usuario_id
                where e.instituicao_id = :i and %3$s
                """.formatted(EM_ABERTO, ESTAGIO_DO_ANO, DO_ANO), instituicaoId, de, ate).getSingleResult();
        return new com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.Percurso(
                n(l[0]), n(l[1]), n(l[2]), n(l[3]), n(l[4]), n(l[5]));
    }

    private static long n(Object o) {
        return ((Number) o).longValue();
    }

    /** Os estudantes ativos com curso que não estão em {@link #comEstagio}. */
    public List<Long> semEstagio(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(DO_ANO + " and not (" + COM_ESTAGIO + ")",
                instituicaoId, cursoId, de, ate);
    }

    /** [início, fim[ do ano letivo ativo da instituição, em Luanda; vazio sem ano ativo. */
    public java.util.Optional<Instant[]> periodoDoAnoAtivo(Long instituicaoId) {
        List<?> linhas = em.createNativeQuery("select inicio, fim from ano_letivo where instituicao_id = :i and ativo")
                .setParameter("i", instituicaoId).getResultList();
        if (linhas.isEmpty()) {
            return java.util.Optional.empty();
        }
        Object[] l = (Object[]) linhas.get(0);
        java.time.ZoneId luanda = java.time.ZoneId.of("Africa/Luanda");
        return java.util.Optional.of(new Instant[] {
                comoData(l[0]).atStartOfDay(luanda).toInstant(),
                comoData(l[1]).plusDays(1).atStartOfDay(luanda).toInstant()});
    }

    private List<Long> idsDeEstudantes(String condicao, Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        String sql = "select e.usuario_id from estudante e join usuario u on u.id = e.usuario_id"
                + " where e.instituicao_id = :i and " + condicao + (cursoId == null ? "" : " and e.curso_id = :c");
        var q = em.createNativeQuery(sql).setParameter("i", instituicaoId)
                .setParameter("de", java.sql.Timestamp.from(de == null ? SEMPRE_DE : de));
        if (sql.contains(":ate")) {
            q.setParameter("ate", java.sql.Timestamp.from(ate == null ? SEMPRE_ATE : ate));
        }
        if (cursoId != null) {
            q.setParameter("c", cursoId);
        }
        List<?> linhas = q.getResultList();
        return linhas.stream().map(l -> ((Number) l).longValue()).toList();
    }

    /**
     * Estágios não interrompidos criados no período, por curso e por tipo: numa empresa parceira, internos e
     * externos (todos contam, venham ou não de uma candidatura).
     */
    public Map<Long, EstagiosPorTipo> estagiosPorCurso(Long instituicaoId, Instant de, Instant ate) {
        TypedQuery<Object[]> q = em.createQuery("""
                select s.estudante.curso.id, s.externo, s.interno, count(s) from Estagio s
                where s.estudante.instituicao.id = :i
                  and s.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO
                  and s.criadoEm >= :de and s.criadoEm < :ate
                group by s.estudante.curso.id, s.externo, s.interno""", Object[].class);
        Map<Long, EstagiosPorTipo> r = new HashMap<>();
        for (Object[] l : periodo(q, instituicaoId, de, ate).getResultList()) {
            if (l[0] == null) {
                continue;
            }
            long n = (Long) l[3];
            boolean externo = (Boolean) l[1];
            boolean interno = (Boolean) l[2];
            EstagiosPorTipo a = r.getOrDefault((Long) l[0], EstagiosPorTipo.NENHUM);
            r.put((Long) l[0], externo ? new EstagiosPorTipo(a.empresa(), a.interno(), a.externo() + n)
                    : interno ? new EstagiosPorTipo(a.empresa(), a.interno() + n, a.externo())
                    : new EstagiosPorTipo(a.empresa() + n, a.interno(), a.externo()));
        }
        return r;
    }

    // ── Painel E4 ──

    /** Estudantes "com estágio" por curso (a mesma condição de {@link #comEstagio}). */
    public Map<Long, Long> comEstagioPorCurso(Long instituicaoId, Instant de, Instant ate) {
        return contarPorCurso(COM_ESTAGIO, instituicaoId, de, ate);
    }

    /** Estudantes ativos com curso sem estágio, por curso (a mesma condição de {@link #semEstagio}). */
    public Map<Long, Long> semEstagioPorCurso(Long instituicaoId, Instant de, Instant ate) {
        return contarPorCurso(DO_ANO + " and not (" + COM_ESTAGIO + ")", instituicaoId, de, ate);
    }

    private Map<Long, Long> contarPorCurso(String condicao, Long instituicaoId, Instant de, Instant ate) {
        String sql = "select e.curso_id, count(*) from estudante e join usuario u on u.id = e.usuario_id"
                + " where e.instituicao_id = :i and " + condicao + " group by e.curso_id";
        Map<Long, Long> r = new HashMap<>();
        for (Object linha : nativa(sql, instituicaoId, de, ate).getResultList()) {
            Object[] l = (Object[]) linha;
            r.put(((Number) l[0]).longValue(), ((Number) l[1]).longValue());
        }
        return r;
    }

    /** Contas de estudante ativas (o que a lista com ativos=true mostra). */
    public long estudantesAtivos(Long instituicaoId) {
        return em.createQuery("""
                        select count(e) from Estudante e where e.instituicao.id = :i and e.usuario.contaAtiva = true""", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
    }

    /** Orientadores da instituição (a mesma condição de OrientadorRepository.pesquisar com termo vazio). */
    public long orientadores(Long instituicaoId) {
        return em.createQuery("select count(o) from Orientador o where o.usuario.instituicao.id = :i", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
    }

    /** Estágios concluídos criados no período (a lista com estado=CONCLUIDO e as datas do ano). */
    public long concluidos(Long instituicaoId, Instant de, Instant ate) {
        Object n = nativa("""
                select count(*) from estagio s join estudante e on e.usuario_id = s.estudante_id
                where e.instituicao_id = :i and s.estado = 'CONCLUIDO' and s.criado_em >= :de and s.criado_em < :ate""",
                instituicaoId, de, ate).getSingleResult();
        return ((Number) n).longValue();
    }

    /** Média das avaliações fechadas dos estágios confirmados no período (como nas Estatísticas do ano). */
    public Double notaMedia(Long instituicaoId, Instant de, Instant ate) {
        Object n = nativa("""
                select avg(a.nota_final) from estagio s join estudante e on e.usuario_id = s.estudante_id
                join avaliacao a on a.estagio_id = s.id
                where e.instituicao_id = :i and a.estado = 'FECHADA' and s.confirmado_em >= :de and s.confirmado_em < :ate""",
                instituicaoId, de, ate).getSingleResult();
        return n == null ? null : umaCasa(((Number) n).doubleValue());
    }

    /** Estágios do estado, da instituição, sem limite de datas. */
    public long estagiosPorEstado(Long instituicaoId, com.insutec.gestao_estagios.estagios.entity.EstadoEstagio estado) {
        return em.createQuery("select count(s) from Estagio s where s.estudante.instituicao.id = :i and s.estado = :estado", Long.class)
                .setParameter("i", instituicaoId).setParameter("estado", estado).getSingleResult();
    }

    /** Todas as empresas com estágios não interrompidos criados no período, por estágios (desc) e nome. */
    public List<EmpresaEstudantes> estudantesPorEmpresa(Long instituicaoId, Instant de, Instant ate) {
        List<?> linhas = nativa("""
                select em.id, em.nome, em.estado_aprovacao = 'INTERNA', em.estado_aprovacao = 'EXTERNA', count(*)
                from estagio s join estudante e on e.usuario_id = s.estudante_id join empresa em on em.id = s.empresa_id
                where e.instituicao_id = :i and s.estado <> 'INTERROMPIDO' and s.criado_em >= :de and s.criado_em < :ate
                group by em.id, em.nome, em.estado_aprovacao
                order by count(*) desc, em.nome""", instituicaoId, de, ate).getResultList();
        return linhas.stream().map(o -> {
            Object[] l = (Object[]) o;
            return new EmpresaEstudantes(((Number) l[0]).longValue(), (String) l[1], (Boolean) l[2], (Boolean) l[3],
                    ((Number) l[4]).longValue());
        }).toList();
    }

    /** Orientadores por estágios em preparação ou em curso (desc) e nome. */
    public List<OrientadorCarga> cargaOrientadores(Long instituicaoId, int limite) {
        List<?> linhas = em.createNativeQuery("""
                select o.usuario_id, u.nome_completo, o.departamento,
                       (select count(*) from estagio s where s.orientador_id = o.usuario_id
                          and s.estado in ('EM_PREPARACAO', 'EM_CURSO')) as n
                from orientador o join usuario u on u.id = o.usuario_id
                where u.instituicao_id = :i
                order by n desc, u.nome_completo
                limit :limite""").setParameter("i", instituicaoId).setParameter("limite", limite).getResultList();
        return linhas.stream().map(o -> {
            Object[] l = (Object[]) o;
            return new OrientadorCarga(((Number) l[0]).longValue(), (String) l[1], (String) l[2], ((Number) l[3]).longValue());
        }).toList();
    }

    /**
     * Empresas com avaliações fechadas de estágios concluídos criados no período, pela média (desc) e nome.
     * concluidos = todos os estágios concluídos do período nessa empresa.
     */
    public List<EmpresaNota> melhorDesempenho(Long instituicaoId, Instant de, Instant ate, int limite) {
        List<?> linhas = nativa("""
                select em.id, em.nome, count(distinct s.id),
                       avg(a.nota_final) filter (where a.estado = 'FECHADA') as media
                from estagio s join estudante e on e.usuario_id = s.estudante_id join empresa em on em.id = s.empresa_id
                left join avaliacao a on a.estagio_id = s.id
                where e.instituicao_id = :i and s.estado = 'CONCLUIDO' and s.criado_em >= :de and s.criado_em < :ate
                group by em.id, em.nome
                having count(*) filter (where a.estado = 'FECHADA') > 0
                order by media desc, em.nome
                limit %d""".formatted(limite), instituicaoId, de, ate).getResultList();
        return linhas.stream().map(o -> {
            Object[] l = (Object[]) o;
            return new EmpresaNota(((Number) l[0]).longValue(), (String) l[1], ((Number) l[2]).longValue(),
                    umaCasa(((Number) l[3]).doubleValue()));
        }).toList();
    }

    /**
     * A tabela «Empresas»: todas as empresas com estágios criados no período, por estágios (desc) e nome.
     * {@code termo} filtra o nome (contém, sem distinguir maiúsculas).
     */
    public Page<EmpresaPainelResponse> empresasDoPainel(
            Long instituicaoId, Instant de, Instant ate, String termo, Pageable pagina) {
        List<?> linhas = nativa("""
                select em.id, em.nome, em.estado_aprovacao = 'INTERNA', em.estado_aprovacao = 'EXTERNA',
                       count(*),
                       count(*) filter (where s.estado in ('EM_PREPARACAO', 'EM_CURSO')),
                       count(*) filter (where s.estado = 'CONCLUIDO'),
                       count(*) filter (where s.estado = 'INTERROMPIDO'),
                       avg(a.nota_final),
                       count(a.id), count(a.id) filter (where a.resultado = 'APROVADO'),
                       count(a.id) filter (where floor(a.nota_final) < 10),
                       count(a.id) filter (where floor(a.nota_final) between 10 and 13),
                       count(a.id) filter (where floor(a.nota_final) between 14 and 16),
                       count(a.id) filter (where floor(a.nota_final) >= 17),
                       count(*) over ()
                from estagio s join estudante e on e.usuario_id = s.estudante_id join empresa em on em.id = s.empresa_id
                left join avaliacao a on a.estagio_id = s.id and a.estado = 'FECHADA'
                where e.instituicao_id = :i and s.criado_em >= :de and s.criado_em < :ate
                  and (:termo = '' or lower(em.nome) like lower(concat('%', :termo, '%')))
                group by em.id, em.nome, em.estado_aprovacao
                order by count(*) desc, em.nome
                limit :limite offset :inicio""", instituicaoId, de, ate)
                .setParameter("termo", termo == null ? "" : termo.trim())
                .setParameter("limite", pagina.getPageSize())
                .setParameter("inicio", pagina.getOffset())
                .getResultList();
        long total = 0;
        List<EmpresaPainelResponse> r = new ArrayList<>();
        for (Object o : linhas) {
            Object[] l = (Object[]) o;
            long fechadas = numero(l[9]);
            total = numero(l[15]);
            r.add(new EmpresaPainelResponse(numero(l[0]), (String) l[1],
                    (Boolean) l[2], (Boolean) l[3], numero(l[4]), numero(l[5]), numero(l[6]), numero(l[7]),
                    l[8] == null ? null : umaCasa(((Number) l[8]).doubleValue()),
                    fechadas == 0 ? null : umaCasa(numero(l[10]) * 100.0 / fechadas),
                    List.of(numero(l[11]), numero(l[12]), numero(l[13]), numero(l[14]))));
        }
        if (r.isEmpty() && pagina.getOffset() > 0) {
            total = contarEmpresasDoPainel(instituicaoId, de, ate, termo);
        }
        return new PageImpl<>(r, pagina, total);
    }

    private long contarEmpresasDoPainel(Long instituicaoId, Instant de, Instant ate, String termo) {
        Object n = nativa("""
                select count(distinct s.empresa_id) from estagio s join estudante e on e.usuario_id = s.estudante_id
                join empresa em on em.id = s.empresa_id
                where e.instituicao_id = :i and s.criado_em >= :de and s.criado_em < :ate
                  and (:termo = '' or lower(em.nome) like lower(concat('%', :termo, '%')))""", instituicaoId, de, ate)
                .setParameter("termo", termo == null ? "" : termo.trim()).getSingleResult();
        return numero(n);
    }

    private static long numero(Object valor) {
        return ((Number) valor).longValue();
    }

    private jakarta.persistence.Query nativa(String sql, Long instituicaoId, Instant de, Instant ate) {
        return em.createNativeQuery(sql).setParameter("i", instituicaoId)
                .setParameter("de", java.sql.Timestamp.from(de == null ? SEMPRE_DE : de))
                .setParameter("ate", java.sql.Timestamp.from(ate == null ? SEMPRE_ATE : ate));
    }

    public static double umaCasa(double valor) {
        return Math.round(valor * 10) / 10.0;
    }

    private static TypedQuery<Object[]> periodo(TypedQuery<Object[]> q, Long instituicaoId, Instant de, Instant ate) {
        return q.setParameter("i", instituicaoId)
                .setParameter("de", de == null ? SEMPRE_DE : de)
                .setParameter("ate", ate == null ? SEMPRE_ATE : ate);
    }

    private static Map<Long, Long> porCurso(TypedQuery<Object[]> q) {
        Map<Long, Long> r = new HashMap<>();
        q.getResultList().forEach(l -> {
            if (l[0] != null) {
                r.put((Long) l[0], (Long) l[1]);
            }
        });
        return r;
    }

    private static java.time.LocalDate comoData(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (java.time.LocalDate) valor;
    }
}
