package com.insutec.gestao_estagios.documentos.repository;

import com.insutec.gestao_estagios.documentos.entity.DocumentoOcorrencia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentoOcorrenciaRepository extends JpaRepository<DocumentoOcorrencia, Long> {

    List<DocumentoOcorrencia> findByDocumento_IdOrderByOcorridoEmAsc(Long documentoId);
}
