package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.AtividadeFase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AtividadeFaseRepository extends JpaRepository<AtividadeFase, Long> {

    List<AtividadeFase> findByEstagio_IdOrderByOrdemAsc(Long estagioId);
}
