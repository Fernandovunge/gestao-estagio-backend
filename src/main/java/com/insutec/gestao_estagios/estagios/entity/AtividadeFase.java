package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Fase do plano de um estágio (cópia da do Plano Base, ajustável). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "atividade_fase")
public class AtividadeFase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 500)
    private String finalidade;

    /** Só nos internos: as horas do módulo do plano do curso (marcam os prazos das suas atividades). */
    @Column(precision = 5, scale = 1)
    private java.math.BigDecimal horas;
}
