package com.insutec.gestao_estagios.empresas.repository;

import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConviteEmpresaRepository extends JpaRepository<ConviteEmpresa, Long> {

    Optional<ConviteEmpresa> findByToken(String token);

    // DELETE direto (não espera pelo flush), para que um novo convite
    // da mesma empresa possa ser inserido logo a seguir na mesma
    // transação sem violar a restrição uk_convite_empresa.
    @Modifying(flushAutomatically = true)
    @Query("delete from ConviteEmpresa c where c.empresa.id = :empresaId")
    void deleteByEmpresaId(@Param("empresaId") Long empresaId);

    Optional<ConviteEmpresa> findByEmpresa_Id(Long empresaId);

    List<ConviteEmpresa> findByEmpresa_IdIn(java.util.Collection<Long> empresaIds);
}
