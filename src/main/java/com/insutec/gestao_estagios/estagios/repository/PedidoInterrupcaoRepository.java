package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;

public interface PedidoInterrupcaoRepository extends JpaRepository<PedidoInterrupcao, Long> {

    Optional<PedidoInterrupcao> findByEstagio_IdAndEstado(Long estagioId, EstadoPedido estado);

    /** Os pedidos de vários estágios num só pedido à base (painel de acompanhamento). */
    List<PedidoInterrupcao> findByEstagio_IdInAndEstado(Collection<Long> estagioIds, EstadoPedido estado);

    List<PedidoInterrupcao> findByEstagio_IdOrderByCriadoEmDesc(Long estagioId);

    /** Fila da coordenação: os pedidos dos estudantes da instituição, do mais antigo para o mais recente. */
    @EntityGraph(attributePaths = {"estagio.estudante.usuario", "estagio.empresa", "pedidoPor"})
    List<PedidoInterrupcao> findByEstagio_Estudante_Instituicao_IdAndEstadoOrderByCriadoEm(Long instituicaoId, EstadoPedido estado);

    @EntityGraph(attributePaths = {"estagio.estudante.usuario", "estagio.empresa", "pedidoPor"})
    List<PedidoInterrupcao> findByEstagio_Estudante_Instituicao_IdOrderByCriadoEm(Long instituicaoId);
}
