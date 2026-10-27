package com.insutec.gestao_estagios.documentos.repository;

import com.insutec.gestao_estagios.documentos.entity.DocumentoEstudante;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DocumentoEstudanteRepository extends JpaRepository<DocumentoEstudante, Long> {

    Optional<DocumentoEstudante> findByEstudante_IdAndTipoDocumento_Id(Long estudanteId, Long tipoId);

    List<DocumentoEstudante> findByEstudante_Id(Long estudanteId);

    /** Fila da coordenação: mais antigos primeiro; tipoId null = todos. */
    @Query("""
            select d from DocumentoEstudante d
            where d.estado = :estado
              and d.tipoDocumento.instituicao.id = :instituicaoId
              and (:tipoId is null or d.tipoDocumento.id = :tipoId)
            order by d.submetidoEm asc, d.id asc
            """)
    Page<DocumentoEstudante> fila(@Param("estado") EstadoDocumento estado,
                                  @Param("instituicaoId") Long instituicaoId,
                                  @Param("tipoId") Long tipoId,
                                  Pageable pageable);
}
