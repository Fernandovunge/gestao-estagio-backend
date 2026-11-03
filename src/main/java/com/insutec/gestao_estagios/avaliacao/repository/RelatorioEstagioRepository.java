package com.insutec.gestao_estagios.avaliacao.repository;

import java.util.List;
import java.util.Collection;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RelatorioEstagioRepository extends JpaRepository<RelatorioEstagio, Long> {

    Optional<RelatorioEstagio> findByAvaliacao_IdAndTipo(Long avaliacaoId, TipoRelatorio tipo);

    List<RelatorioEstagio> findByAvaliacao_IdInAndTipo(Collection<Long> avaliacaoIds, TipoRelatorio tipo);

}
