package com.insutec.gestao_estagios.vagas.repository;

import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VagaRepository extends JpaRepository<Vaga, Long> {

    Page<Vaga> findByEmpresa_Id(Long empresaId, Pageable pageable);

    Page<Vaga> findByEstado(EstadoVaga estado, Pageable pageable);

    Page<Vaga> findByEstadoAndEmpresa_ContaAtivaTrueAndEmpresa_EstadoAprovacao(
            EstadoVaga estado,
            EstadoAprovacaoEmpresa estadoAprovacao,
            Pageable pageable
    );
}
