package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "pedido_interrupcao")
public class PedidoInterrupcao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_por_id")
    private Usuario pedidoPor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrigemEstagio origem;

    @Column(nullable = false, length = 1000)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoPedido estado;

    @Column(length = 1000)
    private String resposta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "respondido_por_id")
    private Usuario respondidoPor;

    @Column(name = "respondido_em")
    private Instant respondidoEm;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;
}
