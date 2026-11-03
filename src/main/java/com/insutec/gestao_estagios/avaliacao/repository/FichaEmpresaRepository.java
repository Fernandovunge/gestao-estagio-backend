package com.insutec.gestao_estagios.avaliacao.repository;

import com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FichaEmpresaRepository extends JpaRepository<FichaEmpresa, Long> {

    Optional<FichaEmpresa> findByAvaliacao_Id(Long avaliacaoId);

    /** As fichas de várias avaliações numa consulta (painel do supervisor). */
    List<FichaEmpresa> findByAvaliacao_IdIn(Collection<Long> avaliacaoIds);
}
