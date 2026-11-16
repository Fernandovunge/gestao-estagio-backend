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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fase_id")
    private PlanoModeloFase fase;

    @Column(length = 10)
    private String codigo;

    @Column(length = 500)
    private String objetivo;

    @ManyToMany
    @JoinTable(name = "plano_modelo_atividade_competencia", joinColumns = @JoinColumn(name = "atividade_id"),
            inverseJoinColumns = @JoinColumn(name = "competencia_id"))
    @OrderBy("nome")
    private java.util.Set<com.insutec.gestao_estagios.competencias.entity.Competencia> competencias = new java.util.LinkedHashSet<>();

    @Column(length = 2000)
    private String orientacoes;

    /** Dia previsto de início (1 = início do estágio); opcional, nunca depois de diaPrazo. */
    @Column(name = "dia_inicio")
    private Integer diaInicio;

    @Column(length = 120)
    private String responsavel;

    @Column(name = "resultado_esperado", length = 500)
    private String resultadoEsperado;

    @Column(name = "criterio_conclusao", length = 500)
    private String criterioConclusao;

    @Column(length = 300)
    private String evidencia;
}
