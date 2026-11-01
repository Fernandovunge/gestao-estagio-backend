package com.insutec.gestao_estagios.avaliacao.repository;

import com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FichaEmpresaRepository extends JpaRepository<FichaEmpresa, Long> {

    Optional<FichaEmpresa> findByAvaliacao_Id(Long avaliacaoId);
}
