package com.insutec.gestao_estagios.vagas.entity;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;

/** Competência pedida por uma vaga. */
@Getter
@Setter
@Entity
@Table(name = "vaga_competencia")
public class VagaCompetencia {

    @EmbeddedId
    private Id id = new Id();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("vagaId")
    @JoinColumn(name = "vaga_id")
    private Vaga vaga;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("competenciaId")
    @JoinColumn(name = "competencia_id")
    private Competencia competencia;

    @Column(nullable = false)
    private boolean obrigatoria;

    @Column(name = "nivel_minimo", nullable = false)
    private Short nivelMinimo;

    protected VagaCompetencia() {
    }

    public VagaCompetencia(Vaga vaga, Competencia competencia, boolean obrigatoria, short nivelMinimo) {
        this.vaga = vaga;
        this.competencia = competencia;
        this.obrigatoria = obrigatoria;
        this.nivelMinimo = nivelMinimo;
        this.id = new Id(vaga.getId(), competencia.getId());
    }

    @Getter
    @Setter
    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "vaga_id")
        private Long vagaId;

        @Column(name = "competencia_id")
        private Long competenciaId;

        public Id() {
        }

        public Id(Long vagaId, Long competenciaId) {
            this.vagaId = vagaId;
            this.competenciaId = competenciaId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Id outro
                    && Objects.equals(vagaId, outro.vagaId)
                    && Objects.equals(competenciaId, outro.competenciaId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(vagaId, competenciaId);
        }
    }
}
