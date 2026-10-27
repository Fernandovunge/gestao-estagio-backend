package com.insutec.gestao_estagios.estudantes.entity;


import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Entity
@Table(name = "estudante")
public class Estudante {

    @Id
    @Column(name = "usuario_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instituicao_id", nullable = false)
    private Instituicao instituicao;

    @Column(
            name = "numero_estudante",
            nullable = false,
            unique = true,
            length = 30
    )
    private String numeroEstudante;

    // Dados académicos (geridos pela coordenação).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "curso_id")
    private Curso curso;

    @Column(name = "ano_curricular")
    private Short anoCurricular;

    // Dados do perfil (editados pelo próprio estudante).
    @Column(columnDefinition = "TEXT")
    private String resumo;

    @Column(length = 180)
    private String localizacao;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Disponibilidade disponibilidade;

    @Column(name = "linkedin_url", length = 255)
    private String linkedinUrl;

    @Column(name = "github_url", length = 255)
    private String githubUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cv_ficheiro_id")
    private Ficheiro cv;

    @Column(name = "aceita_deslocar", nullable = false)
    private boolean aceitaDeslocar;

    // Texto extraído do CV pelo serviço de IA, e o ficheiro de onde veio.
    @Column(name = "cv_texto", columnDefinition = "TEXT")
    private String cvTexto;

    @Column(name = "cv_texto_legivel")
    private Boolean cvTextoLegivel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cv_texto_ficheiro_id")
    private Ficheiro cvTextoFicheiro;

    @OneToMany(mappedBy = "estudante", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<EstudanteCompetencia> competencias = new HashSet<>();

    @OneToMany(mappedBy = "estudante", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<EstudanteIdioma> idiomas = new HashSet<>();

    protected Estudante() {
    }

    public Estudante(Usuario usuario, String numeroEstudante) {
        this.usuario = usuario;
        this.numeroEstudante = numeroEstudante;
    }
}
