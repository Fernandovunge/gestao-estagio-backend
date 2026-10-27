package com.insutec.gestao_estagios.empresas.repository;

import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface ConviteEmpresaRepository extends JpaRepository<ConviteEmpresa, Long> {

    // Método crucial para a busca pública efetuada pela empresa
    Optional<ConviteEmpresa> findByToken(String token);

    // Método auxiliar usado antes de gerar um novo convite para a mesma empresa
     void deleteByEmpresaId(Long empresaId);
}
