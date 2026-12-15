package com.insutec.gestao_estagios.vagas.entity;

import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Entity
@Table(name = "vaga")
public class Vaga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    /** Plano Base mostrado aos candidatos (spec 2026-11-16); opcional. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plano_modelo_id")
    private PlanoModelo planoModelo;

    @Column(nullable = false, length = 180)
    private String titulo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String descricao;

    @Column(columnDefinition = "TEXT")
    private String requisitos;

    @Column(name = "area_formacao", nullable = false, length = 120)
    private String areaFormacao;

    @Column(nullable = false, length = 30)
    private String modalidade;

    @Column(length = 180)
    private String localizacao;

    @Column(name = "numero_vagas", nullable = false)
    private Integer numeroVagas = 1;

    @Column(name = "data_publicacao")
    private Instant dataPublicacao;

    @Column(name = "data_limite_candidatura", nullable = false)
    private LocalDate dataLimiteCandidatura;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoVaga estado = EstadoVaga.RASCUNHO;

    @OneToMany(mappedBy = "vaga", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<VagaCompetencia> competencias = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "vaga_curso_alvo",
            joinColumns = @JoinColumn(name = "vaga_id"),
            inverseJoinColumns = @JoinColumn(name = "curso_id"))
    private Set<Curso> cursosAlvo = new HashSet<>();

    /** Requisitos obrigatórios (elegibilidade, spec 2026-12-10): só os cursos-alvo; ano mínimo; modalidade exigida. */
    @Column(name = "so_cursos_indicados", nullable = false)
    private boolean soCursosIndicados;

    @Column(name = "ano_minimo")
    private Short anoMinimo;

    @Column(name = "modalidade_exigida", nullable = false)
    private boolean modalidadeExigida;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    /** Quando passou a ENCERRADA (V29; nas antigas, a última alteração). Usada no movimento dos relatórios. */
    @Column(name = "encerrada_em")
    private Instant encerradaEm;

    @PrePersist
    protected void aoCriar() {
        Instant agora = Instant.now();
        criadoEm = agora;
        atualizadoEm = agora;

        if (estado == null) {
            estado = EstadoVaga.RASCUNHO;
        }
    }

    @PreUpdate
    protected void aoAtualizar() {
        atualizadoEm = Instant.now();
        if (estado == EstadoVaga.ENCERRADA && encerradaEm == null) {
            encerradaEm = atualizadoEm;
        }
    }
}