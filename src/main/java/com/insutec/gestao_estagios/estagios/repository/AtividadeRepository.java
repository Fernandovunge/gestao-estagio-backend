package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AtividadeRepository extends JpaRepository<Atividade, Long> {

    List<Atividade> findByEstagio_IdOrderByPrazoAscOrdemAsc(Long estagioId);

    List<Atividade> findByEstagio_IdIn(Collection<Long> estagioIds);

    /** Apaga na base (o histórico vai em cascata); só para atividades nunca submetidas, na preparação. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Atividade a where a.id in :ids")
    void apagar(@Param("ids") Collection<Long> ids);
}
