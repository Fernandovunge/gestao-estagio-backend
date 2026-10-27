package com.insutec.gestao_estagios.instituicao.repository;

import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InstituicaoRepository extends JpaRepository<Instituicao, Long> {
    Optional<Instituicao> findBySiglaIgnoreCase(String sigla);
}
