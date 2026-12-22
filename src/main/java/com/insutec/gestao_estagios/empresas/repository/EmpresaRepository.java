package com.insutec.gestao_estagios.empresas.repository;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {
    boolean existsByNif(String nif);

    Optional<Empresa> findByNif(String nif);

    /** Várias de uma vez (lista dos pedidos de estágio externo). */
    List<Empresa> findByNifIn(Collection<String> nifs);

    /** Pesquisa pelo nome ou NIF, sem as empresas dos estágios externos nem a da instituição (não são parceiras). */
    @Query("""
            select e from Empresa e
            where e.estadoAprovacao not in (com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.EXTERNA, com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.INTERNA)
              and (lower(e.nome) like lower(concat('%', :termo, '%')) or lower(e.nif) like lower(concat('%', :termo, '%')))""")
    Page<Empresa> pesquisarParceiras(@Param("termo") String termo, Pageable pageable);

    /**
     * A lista da coordenação: parceiras (sem as dos estágios externos nem a da instituição), pelo nome ou NIF, pelo
     * estado e, com {@code comEstagiarios}, só as com estágios não interrompidos da instituição no ano (criados em [:de, :ate[ ou, com
     * {@code incluirAtivos}, ainda em preparação ou em curso). Por nome.
     */
    @Query("""
            select em from Empresa em
            where em.estadoAprovacao not in (com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.EXTERNA, com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.INTERNA)
              and (:estado is null or em.estadoAprovacao = :estado)
              and (:termo is null or lower(em.nome) like :termo escape '\\' or lower(em.nif) like :termo escape '\\')
              and (:comEstagiarios = false or exists (
                   select s from com.insutec.gestao_estagios.estagios.entity.Estagio s
                   where s.empresa = em and s.estudante.instituicao.id = :instituicaoId
                     and s.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO
                     and ((s.criadoEm >= :de and s.criadoEm < :ate)
                          or (:incluirAtivos = true and s.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO,
                                                                     com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO)))))
            order by lower(em.nome), em.id""")
    Page<Empresa> daCoordenacao(@Param("termo") String termo,
                                @Param("estado") EstadoAprovacaoEmpresa estado,
                                @Param("comEstagiarios") boolean comEstagiarios,
                                @Param("instituicaoId") Long instituicaoId,
                                @Param("de") Instant de,
                                @Param("ate") Instant ate,
                                @Param("incluirAtivos") boolean incluirAtivos,
                                Pageable pageable);

    Optional<Empresa> findByUsuarioResponsavel_Id(Long usuarioId);

    Page<Empresa> findByEstadoAprovacao(
            EstadoAprovacaoEmpresa estado,
            Pageable pageable
    );

    Page<Empresa> findByEstadoAprovacaoNotIn(
            Collection<EstadoAprovacaoEmpresa> estados,
            Pageable pageable
    );

    boolean existsByEmailContacto(String email);
}
