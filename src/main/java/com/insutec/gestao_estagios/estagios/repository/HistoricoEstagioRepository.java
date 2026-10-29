package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.HistoricoEstagio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoEstagioRepository extends JpaRepository<HistoricoEstagio, Long> {

    List<HistoricoEstagio> findByEstagio_IdOrderByCriadoEmAscIdAsc(Long estagioId);
}
