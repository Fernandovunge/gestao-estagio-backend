package com.insutec.gestao_estagios.anoletivo.entity;

import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Ano letivo da instituição, com as datas de cada etapa. Só um está ativo de cada vez. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ano_letivo")
public class AnoLetivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instituicao_id", nullable = false)
    private Instituicao instituicao;

    @Column(nullable = false, length = 20)
    private String designacao;

    @Column(nullable = false)
    private LocalDate inicio;

    @Column(nullable = false)
    private LocalDate fim;

    @Column(nullable = false)
    private Boolean ativo = false;

    /** Percentagem de estudantes com estágio a atingir (1–100); null = sem meta. */
    @Column(name = "meta_colocacao")
    private Integer metaColocacao;

    /** Até quando; null com meta = o fim da etapa de candidaturas. */
    @Column(name = "meta_colocacao_data")
    private LocalDate metaColocacaoData;

    /** Opcional: até quando as notas finais do ano têm de estar fechadas (dentro do ano letivo). */
    @Column(name = "notas_fechadas_ate")
    private LocalDate notasFechadasAte;

    @OneToMany(mappedBy = "anoLetivo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("inicio ASC")
    private List<EtapaAnoLetivo> etapas = new ArrayList<>();
}
