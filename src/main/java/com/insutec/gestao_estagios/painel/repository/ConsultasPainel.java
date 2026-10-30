package com.insutec.gestao_estagios.painel.repository;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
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
        return em.createQuery("select count(e) from Empresa e", Long.class).getSingleResult();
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

    /** Estudantes ativos × tipos do INSUTEC obrigatórios e ativos, sem documento. */
    public long declaracoesPorCarregar(Long instituicaoId) {
        return em.createQuery("""
                        select count(e) from Estudante e, TipoDocumento t
                        where e.instituicao.id = :i and e.usuario.contaAtiva = true
                          and t.instituicao.id = :i and t.ativo = true and t.obrigatorio = true
                          and t.origem = com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO
                          and not exists (select 1 from DocumentoEstudante d
                                          where d.estudante.id = e.id and d.tipoDocumento.id = t.id)""", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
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

    public Map<Long, Long> estudantesAtivosPorCurso(Long instituicaoId) {
        return porCurso(em.createQuery("""
                        select e.curso.id, count(e) from Estudante e
                        where e.instituicao.id = :i and e.usuario.contaAtiva = true and e.curso is not null
                        group by e.curso.id""", Object[].class).setParameter("i", instituicaoId));
    }

    /**
     * "Apto a candidatar-se" (mesma regra de DocumentacaoService.situacao): tem, em PENDENTE ou VALIDADO,
     * um documento de cada tipo obrigatório e ativo — rejeitados, por confirmar e contestados não contam.
     */
    public Map<Long, Long> aptosPorCurso(Long instituicaoId) {
        long obrigatorios = em.createQuery("""
                        select count(t) from TipoDocumento t
                        where t.instituicao.id = :i and t.ativo = true and t.obrigatorio = true""", Long.class)
                .setParameter("i", instituicaoId).getSingleResult();
        return porCurso(em.createQuery("""
                        select e.curso.id, count(e) from Estudante e
                        where e.instituicao.id = :i and e.usuario.contaAtiva = true and e.curso is not null
                          and (select count(d) from DocumentoEstudante d
                               where d.estudante.id = e.id and d.tipoDocumento.ativo = true
                                 and d.tipoDocumento.obrigatorio = true
                                 and d.estado in (com.insutec.gestao_estagios.documentos.entity.EstadoDocumento.PENDENTE,
                                                  com.insutec.gestao_estagios.documentos.entity.EstadoDocumento.VALIDADO)
                              ) = :obrigatorios
                        group by e.curso.id""", Object[].class)
                .setParameter("i", instituicaoId).setParameter("obrigatorios", obrigatorios));
    }

    /** Estágios não interrompidos cuja candidatura foi submetida no período. */
    public Map<Long, Long> estagiosPorCurso(Long instituicaoId, Instant de, Instant ate) {
        return porCurso(periodo(em.createQuery("""
                        select s.estudante.curso.id, count(s) from Estagio s join s.candidatura c
                        where s.estudante.instituicao.id = :i
                          and s.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO
                          and c.submetidaEm >= :de and c.submetidaEm < :ate
                        group by s.estudante.curso.id""", Object[].class), instituicaoId, de, ate));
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
}
