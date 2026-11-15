package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AtividadeRepository extends JpaRepository<Atividade, Long> {

    List<Atividade> findByEstagio_IdOrderByPrazoAscOrdemAsc(Long estagioId);

    List<Atividade> findByEstagio_IdIn(Collection<Long> estagioIds);
}
