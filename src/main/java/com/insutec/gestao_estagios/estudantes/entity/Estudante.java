package com.insutec.gestao_estagios.estudantes.entity;


import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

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

    protected Estudante() {
    }

    public Estudante(Usuario usuario, String numeroEstudante) {
        this.usuario = usuario;
        this.numeroEstudante = numeroEstudante;
    }
}
