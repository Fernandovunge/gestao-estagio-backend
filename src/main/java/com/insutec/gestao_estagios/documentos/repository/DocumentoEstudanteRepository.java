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

    /**
     * Fila da coordenação: primeiro os estudantes com oferta aprovada ou
     * confirmada, ou com estágio externo aprovado (são os que vão começar o estágio), depois os mais antigos.
     * tipoId null = todos os tipos.
     */
    @Query(value = """
            select d from DocumentoEstudante d
            where d.estado = :estado
              and d.tipoDocumento.instituicao.id = :instituicaoId
              and (:tipoId is null or d.tipoDocumento.id = :tipoId)
            order by case when exists (
                         select 1 from Candidatura c
                         where c.estudante.id = d.estudante.id
                           and c.estado in (com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.APROVADA,
                                            com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.CONFIRMADA))
                       or exists (
                         select 1 from PedidoEstagioExterno p
                         where p.estudante.id = d.estudante.id
                           and p.estado = com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno.APROVADO)
                     then 0 else 1 end,
                     d.submetidoEm asc, d.id asc
            """,
            countQuery = """
            select count(d) from DocumentoEstudante d
            where d.estado = :estado
              and d.tipoDocumento.instituicao.id = :instituicaoId
              and (:tipoId is null or d.tipoDocumento.id = :tipoId)
            """)
    Page<DocumentoEstudante> fila(@Param("estado") EstadoDocumento estado,
                                  @Param("instituicaoId") Long instituicaoId,
                                  @Param("tipoId") Long tipoId,
                                  Pageable pageable);
}
