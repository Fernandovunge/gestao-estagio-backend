package com.insutec.gestao_estagios.estagios.repository;

import java.util.Collection;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TarefaRepository extends JpaRepository<Tarefa, Long> {

    List<Tarefa> findByEstagio_IdOrderByDataPrevista(Long estagioId);

    List<Tarefa> findByEstagio_IdAndEstado(Long estagioId, EstadoTarefa estado);

    List<Tarefa> findByEstagio_IdIn(Collection<Long> estagioIds);

}
