package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PedidoInterrupcaoRepository extends JpaRepository<PedidoInterrupcao, Long> {

    Optional<PedidoInterrupcao> findByEstagio_IdAndEstado(Long estagioId, EstadoPedido estado);

    List<PedidoInterrupcao> findByEstagio_IdOrderByCriadoEmDesc(Long estagioId);
}
