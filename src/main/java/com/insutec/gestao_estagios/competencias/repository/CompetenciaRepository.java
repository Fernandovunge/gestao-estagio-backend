package com.insutec.gestao_estagios.competencias.repository;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompetenciaRepository extends JpaRepository<Competencia, Long> {

    Optional<Competencia> findByNomeNormalizado(String nomeNormalizado);

    List<Competencia> findTop20ByNomeNormalizadoContainingOrderByNome(String parteDaChave);
}
