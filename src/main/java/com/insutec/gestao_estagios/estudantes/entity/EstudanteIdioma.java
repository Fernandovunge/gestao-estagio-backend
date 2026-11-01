package com.insutec.gestao_estagios.estudantes.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;

@Getter
@Setter
@Entity
@Table(name = "estudante_idioma")
public class EstudanteIdioma {

    @EmbeddedId
    private Id id = new Id();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("estudanteId")
    @JoinColumn(name = "estudante_id")
    private Estudante estudante;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NivelIdioma nivel;

    protected EstudanteIdioma() {
    }

    public EstudanteIdioma(Estudante estudante, String idioma, NivelIdioma nivel) {
        this.estudante = estudante;
        this.nivel = nivel;
        this.id = new Id(estudante.getId(), idioma);
    }

    public String getIdioma() {
        return id.getIdioma();
    }

    @Getter
    @Setter
    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "estudante_id")
        private Long estudanteId;

        @Column(name = "idioma", length = 60)
        private String idioma;

        public Id() {
        }

        public Id(Long estudanteId, String idioma) {
            this.estudanteId = estudanteId;
            this.idioma = idioma;
        }

        public void setIId(Long id){
            this.estudanteId = id;
        }

        public Long getId(){
            return this.estudanteId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Id outro
                    && Objects.equals(estudanteId, outro.estudanteId)
                    && Objects.equals(idioma, outro.idioma);
        }

        @Override
        public int hashCode() {
            return Objects.hash(estudanteId, idioma);
        }
    }
}
