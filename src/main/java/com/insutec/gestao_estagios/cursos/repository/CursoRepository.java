package com.insutec.gestao_estagios.cursos.repository;

import com.insutec.gestao_estagios.cursos.entity.Curso;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CursoRepository extends JpaRepository<Curso, Long> {

    boolean existsByInstituicao_IdAndNomeIgnoreCase(Long instituicaoId, String nome);

    boolean existsByInstituicao_IdAndNomeIgnoreCaseAndIdNot(Long instituicaoId, String nome, Long id);

    List<Curso> findByInstituicao_IdAndAtivoTrueOrderByNome(Long instituicaoId);

    List<Curso> findByInstituicao_IdOrderByNome(Long instituicaoId);
}
