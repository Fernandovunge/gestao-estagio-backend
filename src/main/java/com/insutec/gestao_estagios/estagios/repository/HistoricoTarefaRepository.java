package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.HistoricoTarefa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoTarefaRepository extends JpaRepository<HistoricoTarefa, Long> {

    List<HistoricoTarefa> findByTarefa_IdOrderByCriadoEmAscIdAsc(Long tarefaId);
}
