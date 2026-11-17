package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.insutec.gestao_estagios.competencias.entity.Competencia;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Cabeçalho do plano de um estágio: enquadramento, objetivos e competências (cópia do Plano Base).
 * formalizadoEm: quando o estágio começou; a partir daí as alterações pedem justificação.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_estagio")
public class PlanoEstagio {

    @Id
    @Column(name = "estagio_id")
    private Long estagioId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "estagio_id")
    private Estagio estagio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modelo_origem_id")
    private PlanoModelo modeloOrigem;

    @Column(length = 120)
    private String departamento;

    @Column(length = 200)
    private String regime;

    @Column(name = "objetivo_geral", length = 1000)
    private String objetivoGeral;

    @ElementCollection
    @CollectionTable(name = "plano_estagio_objetivo", joinColumns = @JoinColumn(name = "estagio_id"))
    @OrderColumn(name = "ordem")
    @Column(name = "texto", nullable = false, length = 300)
    private List<String> objetivosEspecificos = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "plano_estagio_competencia", joinColumns = @JoinColumn(name = "estagio_id"),
            inverseJoinColumns = @JoinColumn(name = "competencia_id"))
    @OrderBy("nome")
    private Set<Competencia> competencias = new LinkedHashSet<>();

    @Column(name = "formalizado_em")
    private Instant formalizadoEm;

    @Version
    private Long versao;
}
