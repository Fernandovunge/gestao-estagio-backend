package com.insutec.gestao_estagios.cartas.repository;

import com.insutec.gestao_estagios.cartas.entity.CoordenadorCurso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CoordenadorCursoRepository extends JpaRepository<CoordenadorCurso, Long> {

    @Query("select c from CoordenadorCurso c where c.usuario.instituicao.id = :i order by c.usuario.nomeCompleto")
    List<CoordenadorCurso> daInstituicao(@Param("i") Long instituicaoId);

    Optional<CoordenadorCurso> findByIdAndUsuario_Instituicao_Id(Long id, Long instituicaoId);

    /** Este coordenador está ativo e coordena o curso. */
    @Query("select count(c) > 0 from CoordenadorCurso c join c.cursos k where c.id = :id and k.id = :curso and c.usuario.contaAtiva = true")
    boolean coordena(@Param("id") Long coordenadorId, @Param("curso") Long cursoId);

    /** Os coordenadores ATIVOS que têm este curso (no máximo um, pela regra do serviço). */
    @Query("select c from CoordenadorCurso c join c.cursos k where k.id = :curso and c.usuario.contaAtiva = true")
    List<CoordenadorCurso> ativosDoCurso(@Param("curso") Long cursoId);
}
