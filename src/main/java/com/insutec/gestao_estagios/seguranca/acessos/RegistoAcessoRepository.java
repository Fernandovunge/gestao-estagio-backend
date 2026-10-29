package com.insutec.gestao_estagios.seguranca.acessos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface RegistoAcessoRepository extends JpaRepository<RegistoAcesso, Long> {

    @Modifying
    @Query("delete from RegistoAcesso r where r.criadoEm < :limite")
    int apagarAnteriores(@Param("limite") Instant limite);
}
