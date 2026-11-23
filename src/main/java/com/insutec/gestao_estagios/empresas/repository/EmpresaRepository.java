package com.insutec.gestao_estagios.empresas.repository;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {
    boolean existsByNif(String nif);

    boolean existsByNifAndIdNot(String nif, Long id);

    Optional<Empresa> findByNif(String nif);

    /** Várias de uma vez (lista dos pedidos de estágio externo). */
    List<Empresa> findByNifIn(Collection<String> nifs);

    /** Pesquisa pelo nome ou NIF, sem as empresas dos estágios externos nem a da instituição (não são parceiras). */
    @Query("""
            select e from Empresa e
            where e.estadoAprovacao not in (com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.EXTERNA, com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.INTERNA)
              and (lower(e.nome) like lower(concat('%', :termo, '%')) or lower(e.nif) like lower(concat('%', :termo, '%')))""")
    Page<Empresa> pesquisarParceiras(@Param("termo") String termo, Pageable pageable);

    Optional<Empresa> findByUsuarioResponsavel_Id(Long usuarioId);

    Page<Empresa> findByEstadoAprovacao(
            com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa estado,
            Pageable pageable
    );

    Page<Empresa> findByEstadoAprovacaoNotIn(
            Collection<com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa> estados,
            Pageable pageable
    );

    boolean existsByEmailContacto(String email);
}
