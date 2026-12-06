package com.insutec.gestao_estagios.cartas.repository;

import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.entity.PedidoCarta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PedidoCartaRepository extends JpaRepository<PedidoCarta, Long> {

    List<PedidoCarta> findByEstudante_IdOrderByCriadoEmDesc(Long estudanteId);

    long countByEstudante_IdAndEstadoIn(Long estudanteId, Collection<EstadoCarta> estados);

    boolean existsByEstudante_IdAndEntidadeChaveAndEstadoIn(Long estudanteId, String chave, Collection<EstadoCarta> estados);

    Optional<PedidoCarta> findByIdAndEstudante_Id(Long id, Long estudanteId);

    Optional<PedidoCarta> findByIdAndEstudante_Instituicao_Id(Long id, Long instituicaoId);

    @Query("""
            select p from PedidoCarta p where p.estudante.instituicao.id = :i and (:estado is null or p.estado = :estado)
            order by p.criadoEm desc
            """)
    Page<PedidoCarta> daInstituicao(@Param("i") Long instituicaoId, @Param("estado") EstadoCarta estado, Pageable pageable);

    /** Os pedidos destes cursos num estado (o coordenador de curso só vê os seus). */
    @Query("select p from PedidoCarta p where p.estudante.curso.id in :cursos and p.estado in :estados order by p.criadoEm")
    List<PedidoCarta> dosCursos(@Param("cursos") Collection<Long> cursos, @Param("estados") Collection<EstadoCarta> estados);

    Optional<PedidoCarta> findByCodigo(String codigo);
}
