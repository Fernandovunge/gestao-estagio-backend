package com.insutec.gestao_estagios.vagas.entity;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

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

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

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
    }
}