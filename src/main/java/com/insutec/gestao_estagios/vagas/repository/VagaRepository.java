package com.insutec.gestao_estagios.vagas.repository;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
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

import java.time.LocalDate;
import java.util.Collection;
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

    /**
     * As vagas abertas a candidaturas: publicadas, de empresa ativa e aprovada, dentro do prazo e com pelo menos um lugar
     * livre (os lugares menos as candidaturas que os ocupam: ofertas por responder e confirmações).
     */
    @Query("""
            select v from Vaga v
            where v.estado = com.insutec.gestao_estagios.vagas.entity.EstadoVaga.PUBLICADA
              and v.empresa.contaAtiva = true
              and v.empresa.estadoAprovacao = com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa.APROVADA
              and v.dataLimiteCandidatura >= :hoje
              and v.numeroVagas > (select count(c) from Candidatura c where c.vaga = v and c.estado in :ocupam)
            """)
    Page<Vaga> abertasACandidaturas(@Param("hoje") LocalDate hoje,
                                    @Param("ocupam") Collection<EstadoCandidatura> ocupam, Pageable pageable);
}
