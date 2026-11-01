package com.insutec.gestao_estagios.apoio.repository;

import com.insutec.gestao_estagios.apoio.entity.DocumentoApoio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentoApoioRepository extends JpaRepository<DocumentoApoio, Long> {

    List<DocumentoApoio> findByInstituicao_IdOrderByCriadoEmDesc(Long instituicaoId);

    List<DocumentoApoio> findByInstituicao_IdAndAtivoTrueOrderByCriadoEmDesc(Long instituicaoId);

    List<DocumentoApoio> findByAtivoTrueOrderByCriadoEmDesc();

    Optional<DocumentoApoio> findByIdAndInstituicao_Id(Long id, Long instituicaoId);
}
