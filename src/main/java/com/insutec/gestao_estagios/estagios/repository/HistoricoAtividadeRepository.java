package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.HistoricoAtividade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoAtividadeRepository extends JpaRepository<HistoricoAtividade, Long> {

    List<HistoricoAtividade> findByAtividade_IdOrderByCriadoEmAscIdAsc(Long atividadeId);
}
