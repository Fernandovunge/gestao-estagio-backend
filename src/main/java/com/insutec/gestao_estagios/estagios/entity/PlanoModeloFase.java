package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Fase de um Plano Base (spec 2026-11-16): agrupa atividades numa sequência; não é obrigatória. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_modelo_fase")
public class PlanoModeloFase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modelo_id", nullable = false)
    private PlanoModelo modelo;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 500)
    private String finalidade;
}
