package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.Observacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ObservacaoRepository extends JpaRepository<Observacao, Long> {

    List<Observacao> findByEstagio_IdOrderByCriadoEmDesc(Long estagioId);

    List<Observacao> findByRegisto_IdOrderByCriadoEmDesc(Long registoId);

    long countByEstagio_Id(Long estagioId);
}
