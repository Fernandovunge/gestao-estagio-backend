package com.insutec.gestao_estagios.identity.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Pedido de mudança do email de entrada, confirmado por link enviado ao email novo (spec 2026-11-21). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "alteracao_email")
public class AlteracaoEmail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "email_novo", nullable = false, length = 254)
    private String emailNovo;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_por_id")
    private Usuario pedidoPor;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "confirmado_em")
    private Instant confirmadoEm;

    @Column(name = "anulado_em")
    private Instant anuladoEm;

    public boolean valido(Instant agora) {
        return confirmadoEm == null && anuladoEm == null && expiraEm.isAfter(agora);
    }
}
