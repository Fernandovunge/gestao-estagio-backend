package com.insutec.gestao_estagios.vagas.repository;

import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

import java.util.Optional;

public interface VagaRepository extends JpaRepository<Vaga, Long> {

    /** Vagas num estado que mostram um Plano Base (spec 2026-11-16). */
    List<Vaga> findByPlanoModelo_IdAndEstadoOrderByIdAsc(Long planoModeloId, EstadoVaga estado);

    /** Bloqueia a linha da vaga até ao fim da transação (confirmações simultâneas). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vaga v where v.id = :id")
    Optional<Vaga> findByIdParaAtualizar(@Param("id") Long id);

    Page<Vaga> findByEmpresa_Id(Long empresaId, Pageable pageable);

    Page<Vaga> findByEmpresa_IdOrderByCriadoEmDesc(Long empresaId, Pageable pageable);

    Page<Vaga> findByEmpresa_IdAndEstadoOrderByCriadoEmDesc(Long empresaId, EstadoVaga estado, Pageable pageable);

    Page<Vaga> findByEstado(EstadoVaga estado, Pageable pageable);

    Page<Vaga> findByEstadoAndEmpresa_ContaAtivaTrueAndEmpresa_EstadoAprovacao(
            EstadoVaga estado,
            EstadoAprovacaoEmpresa estadoAprovacao,
            Pageable pageable
    );
}
