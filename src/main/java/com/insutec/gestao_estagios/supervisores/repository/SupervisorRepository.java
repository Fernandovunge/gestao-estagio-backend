package com.insutec.gestao_estagios.supervisores.repository;

import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SupervisorRepository extends JpaRepository<Supervisor, Long> {

    Optional<Supervisor> findByIdAndEmpresa_Id(Long id, Long empresaId);

    Page<Supervisor> findByEmpresa_Id(Long empresaId, Pageable pageable);
}
