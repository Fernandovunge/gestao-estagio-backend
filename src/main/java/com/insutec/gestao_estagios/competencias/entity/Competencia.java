package com.insutec.gestao_estagios.competencias.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "competencia")
public class Competencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String nome;

    // Chave sem acentos/maiúsculas/espaços extra, usada para evitar duplicados.
    @Column(name = "nome_normalizado", nullable = false, unique = true, length = 80)
    private String nomeNormalizado;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @PrePersist
    protected void aoCriar() {
        criadoEm = Instant.now();
    }
}
