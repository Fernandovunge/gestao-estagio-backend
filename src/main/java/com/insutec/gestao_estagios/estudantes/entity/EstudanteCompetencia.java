package com.insutec.gestao_estagios.estudantes.entity;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;

@Getter
@Setter
@Entity
@Table(name = "estudante_competencia")
public class EstudanteCompetencia {

    @EmbeddedId
    private Id id = new Id();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("estudanteId")
    @JoinColumn(name = "estudante_id")
    private Estudante estudante;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("competenciaId")
    @JoinColumn(name = "competencia_id")
    private Competencia competencia;

    @Column(nullable = false)
    private Short nivel;

    protected EstudanteCompetencia() {
    }

    public EstudanteCompetencia(Estudante estudante, Competencia competencia, short nivel) {
        this.estudante = estudante;
        this.competencia = competencia;
        this.nivel = nivel;
        this.id = new Id(estudante.getId(), competencia.getId());
    }

    @Getter
    @Setter
    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "estudante_id")
        private Long estudanteId;

        @Column(name = "competencia_id")
        private Long competenciaId;

        public Id() {
        }

        public Id(Long estudanteId, Long competenciaId) {
            this.estudanteId = estudanteId;
            this.competenciaId = competenciaId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Id outro
                    && Objects.equals(estudanteId, outro.estudanteId)
                    && Objects.equals(competenciaId, outro.competenciaId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(estudanteId, competenciaId);
        }
    }
}
