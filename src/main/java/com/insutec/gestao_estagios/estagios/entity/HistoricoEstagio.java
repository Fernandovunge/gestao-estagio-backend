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
@Table(name = "estagio_historico")
public class HistoricoEstagio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EventoEstagio evento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrigemEstagio origem;

    /** Vazio quando foi o sistema. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private Usuario autor;

    @Column(length = 1000)
    private String detalhe;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;
}
