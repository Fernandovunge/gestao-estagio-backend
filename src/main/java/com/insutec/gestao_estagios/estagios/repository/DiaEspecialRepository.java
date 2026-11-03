package com.insutec.gestao_estagios.estagios.repository;

import java.util.Collection;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DiaEspecialRepository extends JpaRepository<DiaEspecial, Long> {

    Optional<DiaEspecial> findByEstagio_IdAndData(Long estagioId, LocalDate data);

    List<DiaEspecial> findByEstagio_IdOrderByData(Long estagioId);

    List<DiaEspecial> findByEstagio_IdIn(Collection<Long> estagioIds);

}
