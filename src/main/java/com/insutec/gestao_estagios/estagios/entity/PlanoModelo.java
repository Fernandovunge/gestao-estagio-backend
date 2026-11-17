package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Modelo de plano de atividades de uma empresa, para aplicar a vários estágios. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_modelo")
public class PlanoModelo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 1000)
    private String descricao;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(length = 120)
    private String departamento;

    @Column(length = 200)
    private String regime;

    @Column(name = "objetivo_geral", length = 1000)
    private String objetivoGeral;

    @ElementCollection
    @CollectionTable(name = "plano_modelo_objetivo", joinColumns = @JoinColumn(name = "modelo_id"))
    @OrderColumn(name = "ordem")
    @Column(name = "texto", nullable = false, length = 300)
    private List<String> objetivosEspecificos = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "plano_modelo_curso", joinColumns = @JoinColumn(name = "modelo_id"),
            inverseJoinColumns = @JoinColumn(name = "curso_id"))
    private java.util.Set<com.insutec.gestao_estagios.cursos.entity.Curso> cursos = new java.util.LinkedHashSet<>();

    @ManyToMany
    @JoinTable(name = "plano_modelo_competencia", joinColumns = @JoinColumn(name = "modelo_id"),
            inverseJoinColumns = @JoinColumn(name = "competencia_id"))
    @OrderBy("nome")
    private java.util.Set<com.insutec.gestao_estagios.competencias.entity.Competencia> competencias = new java.util.LinkedHashSet<>();

    @OneToMany(mappedBy = "modelo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<PlanoModeloFase> fases = new ArrayList<>();

    @OneToMany(mappedBy = "modelo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<PlanoModeloAtividade> atividades = new ArrayList<>();

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Version
    private Long versao;
}
