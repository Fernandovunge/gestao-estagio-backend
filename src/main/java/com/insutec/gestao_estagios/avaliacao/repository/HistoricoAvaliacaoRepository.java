package com.insutec.gestao_estagios.avaliacao.repository;

import com.insutec.gestao_estagios.avaliacao.entity.HistoricoAvaliacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoAvaliacaoRepository extends JpaRepository<HistoricoAvaliacao, Long> {

    List<HistoricoAvaliacao> findByAvaliacao_IdOrderByCriadoEmAscIdAsc(Long avaliacaoId);
}
