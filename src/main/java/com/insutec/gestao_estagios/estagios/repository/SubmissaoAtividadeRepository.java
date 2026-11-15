package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SubmissaoAtividadeRepository extends JpaRepository<SubmissaoAtividade, Long> {

    /** A entrega a que pertence um anexo. */
    @Query("select s from SubmissaoAtividade s join s.anexos f where f.id = :ficheiroId")
    Optional<SubmissaoAtividade> doAnexo(@Param("ficheiroId") Long ficheiroId);
}
