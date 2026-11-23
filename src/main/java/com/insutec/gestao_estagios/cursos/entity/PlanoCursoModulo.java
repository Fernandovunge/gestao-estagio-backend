package com.insutec.gestao_estagios.cursos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Módulo do plano do curso: nome, objetivo, horas (que marcam os prazos) e atividades. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_curso_modulo")
public class PlanoCursoModulo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plano_id", nullable = false)
    private PlanoCurso plano;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 1000)
    private String objetivo;

    @Column(nullable = false, precision = 5, scale = 1)
    private BigDecimal horas;

    @OneToMany(mappedBy = "modulo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<PlanoCursoAtividade> atividades = new ArrayList<>();
}
