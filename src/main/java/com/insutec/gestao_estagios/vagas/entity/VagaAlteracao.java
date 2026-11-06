package com.insutec.gestao_estagios.vagas.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;

/** Um campo alterado numa vaga publicada: quem, quando, antes e depois. */
@Getter
@Entity
@Table(name = "vaga_alteracao")
public class VagaAlteracao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vaga_id", nullable = false)
    private Vaga vaga;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alterado_por", nullable = false)
    private Usuario alteradoPor;

    @Column(name = "alterado_em", nullable = false)
    private Instant alteradoEm;

    @Column(nullable = false, length = 40)
    private String campo;

    private String antes;

    private String depois;

    protected VagaAlteracao() {
    }

    public VagaAlteracao(Vaga vaga, Usuario alteradoPor, Instant alteradoEm, String campo, String antes, String depois) {
        this.vaga = vaga;
        this.alteradoPor = alteradoPor;
        this.alteradoEm = alteradoEm;
        this.campo = campo;
        this.antes = antes;
        this.depois = depois;
    }
}
