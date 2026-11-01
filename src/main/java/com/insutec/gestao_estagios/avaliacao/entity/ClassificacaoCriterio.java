package com.insutec.gestao_estagios.avaliacao.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Nota de um critério a)–g) dada pelo orientador (0 a 20, em meios valores). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "classificacao_criterio")
public class ClassificacaoCriterio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "avaliacao_id", nullable = false)
    private Avaliacao avaliacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(1)")
    private CriterioRelatorio criterio;

    @Column(nullable = false, precision = 3, scale = 1)
    private BigDecimal nota;

    @Column(length = 1000)
    private String comentario;
}
