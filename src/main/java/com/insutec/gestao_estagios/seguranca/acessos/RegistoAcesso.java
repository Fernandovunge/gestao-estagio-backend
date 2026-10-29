package com.insutec.gestao_estagios.seguranca.acessos;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Um acesso ao login ou à senha. Só se escreve, nunca se altera. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "registo_acesso")
public class RegistoAcesso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Vazio quando a conta não foi identificada. */
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(length = 254)
    private String identificador;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EventoAcesso evento;

    @Column(length = 45)
    private String ip;

    @Column(name = "user_agent", length = 300)
    private String userAgent;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;
}
