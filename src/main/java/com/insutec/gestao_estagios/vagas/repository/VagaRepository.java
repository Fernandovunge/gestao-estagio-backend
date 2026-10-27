package com.insutec.gestao_estagios.vagas.repository;

import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import lombok.extern.java.Log;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VagaRepository extends JpaRepository<Vaga, Log> {
    Optional<Vaga> findById(Long id);
    Page<Vaga> findByEmpresa_Id(Long empresaId, Pageable pageable);

    Page<Vaga> findByEstado(
            EstadoVaga estado,
            Pageable pageable
    );

    Page<Vaga> findByEstadoAndEmpresa_ContaAtivaTrueAndEmpresa_EstadoAprovacao(
            EstadoVaga estado,
            com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa estadoAprovacao,
            Pageable pageable
    );
}
