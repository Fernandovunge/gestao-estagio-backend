package com.insutec.gestao_estagios.identity.repository;

import com.insutec.gestao_estagios.identity.entity.Papel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
@Repository
public interface PapelRepository extends JpaRepository<Papel,Long> {
    Optional<Papel> findByNome(String nome);

    @Query("SELECT p FROM Papel p WHERE LOWER(p.nome) LIKE LOWER(CONCAT('%', :nome, '%'))")
    List<Papel> filtrarPapelPorNome(@Param("nome") String nome);

}
