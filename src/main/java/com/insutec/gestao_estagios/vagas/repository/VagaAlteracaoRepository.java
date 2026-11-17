package com.insutec.gestao_estagios.vagas.repository;

import com.insutec.gestao_estagios.vagas.entity.VagaAlteracao;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VagaAlteracaoRepository extends JpaRepository<VagaAlteracao, Long> {

    /** Já houve hoje uma alteração deste campo na vaga? (um só aviso por dia — spec 2026-11-16) */
    boolean existsByVaga_IdAndCampoAndAlteradoEmGreaterThanEqual(Long vagaId, String campo, java.time.Instant desde);

    @EntityGraph(attributePaths = "alteradoPor")
    List<VagaAlteracao> findByVaga_IdOrderByAlteradoEmDescIdDesc(Long vagaId);
}
