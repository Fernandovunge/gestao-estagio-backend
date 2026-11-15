package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PlanoModeloRepository extends JpaRepository<PlanoModelo, Long> {

    Optional<PlanoModelo> findByIdAndEmpresa_Id(Long id, Long empresaId);

    /** ativo null = todos. */
    @Query("""
            select m from PlanoModelo m where m.empresa.id = :empresaId and (:ativo is null or m.ativo = :ativo)
            order by lower(m.nome)""")
    List<PlanoModelo> daEmpresa(@Param("empresaId") Long empresaId, @Param("ativo") Boolean ativo);

    @Query("""
            select count(m) > 0 from PlanoModelo m where m.empresa.id = :empresaId and m.ativo = true
              and lower(m.nome) = lower(:nome) and (:excluirId is null or m.id <> :excluirId)""")
    boolean nomeEmUso(@Param("empresaId") Long empresaId, @Param("nome") String nome, @Param("excluirId") Long excluirId);
}
