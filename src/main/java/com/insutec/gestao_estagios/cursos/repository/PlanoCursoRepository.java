package com.insutec.gestao_estagios.cursos.repository;

import com.insutec.gestao_estagios.cursos.entity.PlanoCurso;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlanoCursoRepository extends JpaRepository<PlanoCurso, Long> {

    Optional<PlanoCurso> findByCurso_Id(Long cursoId);

    boolean existsByCurso_Id(Long cursoId);
}
