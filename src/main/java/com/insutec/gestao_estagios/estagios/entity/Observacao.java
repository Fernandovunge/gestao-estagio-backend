package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Observação do orientador sobre o estágio ou sobre um registo. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "observacao")
public class Observacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registo_id")
    private RegistoDiario registo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private Usuario autor;

    @Column(nullable = false, length = 2000)
    private String texto;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "editado_em")
    private Instant editadoEm;
}
