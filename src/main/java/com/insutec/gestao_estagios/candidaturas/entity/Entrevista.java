package com.insutec.gestao_estagios.candidaturas.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "entrevista")
public class Entrevista {

    @Id
    @Column(name = "candidatura_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "candidatura_id")
    private Candidatura candidatura;

    @Column(name = "data_hora", nullable = false)
    private Instant dataHora;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FormatoEntrevista formato;

    @Column(length = 255)
    private String local;

    @Column(length = 500)
    private String link;

    @Column(length = 1000)
    private String notas;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    @PrePersist
    @PreUpdate
    protected void aoGuardar() {
        atualizadaEm = Instant.now();
    }
}
