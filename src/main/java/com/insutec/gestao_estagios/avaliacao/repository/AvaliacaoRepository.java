package com.insutec.gestao_estagios.avaliacao.repository;

import java.util.List;
import java.util.Collection;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AvaliacaoRepository extends JpaRepository<Avaliacao, Long> {

    Optional<Avaliacao> findByEstagio_Id(Long estagioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Avaliacao a where a.estagio.id = :estagioId")
    Optional<Avaliacao> findByEstagioIdParaAtualizar(@Param("estagioId") Long estagioId);

    /** Só estágios concluídos; cada filtro null não filtra. */
    @Query("""
            select a from Avaliacao a join a.estagio e
            where e.estado = com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO
              and (:orientadorId is null or e.orientador.id = :orientadorId)
              and (:instituicaoId is null or e.estudante.instituicao.id = :instituicaoId)
              and (:estado is null or a.estado = :estado)
            """)
    Page<Avaliacao> pesquisar(@Param("orientadorId") Long orientadorId,
                              @Param("instituicaoId") Long instituicaoId,
                              @Param("estado") EstadoAvaliacao estado,
                              Pageable pageable);

    List<Avaliacao> findByEstagio_IdIn(Collection<Long> estagioIds);

}
