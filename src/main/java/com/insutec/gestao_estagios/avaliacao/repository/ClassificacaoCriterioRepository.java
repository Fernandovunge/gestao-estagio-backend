package com.insutec.gestao_estagios.avaliacao.repository;

import com.insutec.gestao_estagios.avaliacao.entity.ClassificacaoCriterio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassificacaoCriterioRepository extends JpaRepository<ClassificacaoCriterio, Long> {

    List<ClassificacaoCriterio> findByAvaliacao_IdOrderByCriterio(Long avaliacaoId);

    boolean existsByAvaliacao_Id(Long avaliacaoId);
}
