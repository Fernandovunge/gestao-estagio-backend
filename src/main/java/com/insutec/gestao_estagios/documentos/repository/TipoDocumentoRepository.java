package com.insutec.gestao_estagios.documentos.repository;

import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TipoDocumentoRepository extends JpaRepository<TipoDocumento, Long> {

    boolean existsByInstituicao_IdAndNomeIgnoreCase(Long instituicaoId, String nome);

    boolean existsByInstituicao_IdAndNomeIgnoreCaseAndIdNot(Long instituicaoId, String nome, Long id);

    List<TipoDocumento> findByInstituicao_IdOrderByNome(Long instituicaoId);

    List<TipoDocumento> findByInstituicao_IdAndAtivoTrueOrderByNome(Long instituicaoId);

    Optional<TipoDocumento> findByIdAndInstituicao_Id(Long id, Long instituicaoId);
}
