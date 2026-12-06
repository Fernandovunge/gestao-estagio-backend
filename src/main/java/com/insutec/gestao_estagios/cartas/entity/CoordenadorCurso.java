package com.insutec.gestao_estagios.cartas.entity;

import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/** Coordenador de um ou mais cursos: assina as cartas de estágio dos estudantes desses cursos (spec 2026-12-06). */
@Getter
@Setter
@Entity
@Table(name = "coordenador_curso")
public class CoordenadorCurso {

    @Id
    @Column(name = "usuario_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /** "MSc.", "Eng.", "Dr."…; pode faltar. */
    @Column(length = 30)
    private String titulo;

    /** Como aparece na carta, ex.: "Coordenador dos Cursos das Engenharias". */
    @Column(nullable = false, length = 150)
    private String cargo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assinatura_ficheiro_id")
    private Ficheiro assinatura;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "coordenador_curso_curso", joinColumns = @JoinColumn(name = "coordenador_id"),
            inverseJoinColumns = @JoinColumn(name = "curso_id"))
    private Set<Curso> cursos = new HashSet<>();
}
