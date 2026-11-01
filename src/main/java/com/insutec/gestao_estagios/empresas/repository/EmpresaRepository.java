package com.insutec.gestao_estagios.empresas.repository;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {
    boolean existsByNif(String nif);

    boolean existsByNifAndIdNot(String nif, Long id);

    Optional<Empresa> findByNif(String nif);

    Optional<Empresa> findByUsuarioResponsavel_Id(Long usuarioId);

    Page<Empresa> findByNomeContainingIgnoreCaseOrNifContainingIgnoreCase(
            String nome,
            String nif,
            Pageable pageable
    );

    Page<Empresa> findByEstadoAprovacao(
            com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa estado,
            Pageable pageable
    );

    Page<Empresa> findByEstadoAprovacaoNot(
            com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa estado,
            Pageable pageable
    );

    boolean existsByEmailContacto(String email);
}
