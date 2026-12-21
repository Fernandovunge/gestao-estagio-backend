package com.insutec.gestao_estagios.anoletivo.repository;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnoLetivoRepository extends JpaRepository<AnoLetivo, Long> {

    Optional<AnoLetivo> findByInstituicao_IdAndAtivoTrue(Long instituicaoId);

    Optional<AnoLetivo> findByIdAndInstituicao_Id(Long id, Long instituicaoId);

    List<AnoLetivo> findByInstituicao_IdOrderByInicioDesc(Long instituicaoId);

    /** O ano anterior: o último que acabou antes de {@code antesDe}. */
    Optional<AnoLetivo> findFirstByInstituicao_IdAndFimBeforeOrderByFimDesc(Long instituicaoId, java.time.LocalDate antesDe);

    boolean existsByInstituicao_IdAndDesignacao(Long instituicaoId, String designacao);

    boolean existsByInstituicao_IdAndDesignacaoAndIdNot(Long instituicaoId, String designacao, Long id);
}
