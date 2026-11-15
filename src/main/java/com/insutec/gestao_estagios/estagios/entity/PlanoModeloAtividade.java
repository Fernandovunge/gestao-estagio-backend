package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Atividade de um modelo; o prazo é relativo ao início do estágio (dia 1 = data de início). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_modelo_atividade")
public class PlanoModeloAtividade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modelo_id", nullable = false)
    private PlanoModelo modelo;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(length = 2000)
    private String descricao;

    @Column(name = "dia_prazo", nullable = false)
    private int diaPrazo;
}
