package com.insutec.gestao_estagios.estudantes.repository;

import com.insutec.gestao_estagios.estudantes.entity.AreaInteresse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AreaInteresseRepository extends JpaRepository<AreaInteresse, Long> {

    List<AreaInteresse> findAllByOrderByNomeAsc();
}
