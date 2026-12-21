package com.insutec.gestao_estagios.painel.repository;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import com.insutec.gestao_estagios.documentos.service.FaseEstudante;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse.EstagiosPorTipo;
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
     * "Com estágio" (painel E4): conta ativa, curso definido e um estágio não interrompido criado em [:de, :ate[.
     * Condição sobre o estudante {@code e} e a sua conta {@code u}; a mesma na contagem e na lista.
     */
    public static final String COM_ESTAGIO = """
            u.conta_ativa and e.curso_id is not null
              and exists (select 1 from estagio s where s.estudante_id = e.usuario_id and s.estado <> 'INTERROMPIDO'
                          and s.criado_em >= :de and s.criado_em < :ate)
            """;

    /** Os estudantes com estágio no período (a lista que o número "Com estágio" abre). */
    public List<Long> comEstagio(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes(COM_ESTAGIO, instituicaoId, cursoId, de, ate);
    }

    /** Os estudantes ativos com curso que não estão em {@link #comEstagio}. */
    public List<Long> semEstagio(Long instituicaoId, Long cursoId, Instant de, Instant ate) {
        return idsDeEstudantes("u.conta_ativa and e.curso_id is not null and not (" + COM_ESTAGIO + ")",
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
                .setParameter("de", java.sql.Timestamp.from(de == null ? SEMPRE_DE : de))
                .setParameter("ate", java.sql.Timestamp.from(ate == null ? SEMPRE_ATE : ate));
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
