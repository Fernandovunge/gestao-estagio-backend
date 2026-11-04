package com.insutec.gestao_estagios.notificacao.entity;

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
@Table(name = "notificacao")
public class Notificacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destinatario_id", nullable = false)
    private Usuario destinatario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private TipoNotificacao tipo;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(nullable = false, length = 500)
    private String mensagem;

    /** Caminho no frontend (por exemplo /estudante/candidaturas). */
    @Column(length = 300)
    private String link;

    /** Objeto do aviso (por exemplo candidatura:42), para não repetir lembretes. */
    @Column(length = 60)
    private String referencia;

    @Column(name = "lida_em")
    private Instant lidaEm;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_estado", nullable = false, length = 20)
    private EstadoEmail emailEstado = EstadoEmail.NAO_APLICAVEL;

    @Column(name = "email_tentativas", nullable = false)
    private short emailTentativas;

    @Column(name = "email_proxima_tentativa")
    private Instant emailProximaTentativa;
}
