package com.insutec.gestao_estagios.externos.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PedidoEstagioExternoRepository extends JpaRepository<PedidoEstagioExterno, Long> {

    /** O ficheiro é o relatório de um pedido de estágio já concluído (nunca se apaga). */
    boolean existsByRelatorio_Id(Long ficheiroId);

    boolean existsByEstudante_IdAndEstadoIn(Long estudanteId, Collection<EstadoPedidoExterno> estados);

    Optional<PedidoEstagioExterno> findFirstByEstudante_IdAndEstadoInOrderByCriadoEmDesc(
            Long estudanteId, Collection<EstadoPedidoExterno> estados);

    List<PedidoEstagioExterno> findByEstudante_IdOrderByCriadoEmDesc(Long estudanteId);

    /** Pedidos da instituição, os mais antigos primeiro (fila); estado opcional. Traz o estudante e o comprovativo. */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "comprovativo"})
    @Query("""
            select p from PedidoEstagioExterno p
            where p.estudante.instituicao.id = :instituicaoId and (:estado is null or p.estado = :estado)
            order by p.criadoEm asc""")
    Page<PedidoEstagioExterno> daInstituicao(Long instituicaoId, EstadoPedidoExterno estado, Pageable pageable);

    /** Pendente, ou aprovado com um estágio ainda por terminar (nem interrompido nem concluído). */
    @Query("""
            select count(p) > 0 from PedidoEstagioExterno p left join p.estagio e
            where p.estudante.id = :estudanteId
              and (p.estado = com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno.PENDENTE
                   or (p.estado = com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno.APROVADO
                       and (e is null or e.estado not in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO,
                                                          com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO))))""")
    boolean ativoDoEstudante(Long estudanteId);

    /** O estado dos pedidos ativos (no máximo um, na prática). */
    @Query("""
            select p.estado from PedidoEstagioExterno p left join p.estagio e
            where p.estudante.id = :estudanteId
              and (p.estado = com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno.PENDENTE
                   or (p.estado = com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno.APROVADO
                       and (e is null or e.estado not in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO,
                                                          com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO))))
            order by p.criadoEm desc""")
    List<EstadoPedidoExterno> ativosDoEstudante(Long estudanteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PedidoEstagioExterno p where p.id = :id")
    Optional<PedidoEstagioExterno> findByIdParaAtualizar(Long id);
}
