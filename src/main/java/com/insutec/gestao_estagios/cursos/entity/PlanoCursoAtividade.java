package com.insutec.gestao_estagios.cursos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Atividade de um módulo do plano do curso. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_curso_atividade")
public class PlanoCursoAtividade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modulo_id", nullable = false)
    private PlanoCursoModulo modulo;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(length = 2000)
    private String descricao;
}
