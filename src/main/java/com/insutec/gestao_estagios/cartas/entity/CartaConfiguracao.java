package com.insutec.gestao_estagios.cartas.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** O texto da carta de estágio, o carimbo e o logótipo de uma instituição. {@code texto} nulo = o texto inicial. */
@Getter
@Setter
@Entity
@Table(name = "carta_configuracao")
public class CartaConfiguracao {

    @Id
    @Column(name = "instituicao_id")
    private Long instituicaoId;

    @Column(columnDefinition = "text")
    private String texto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "carimbo_ficheiro_id")
    private Ficheiro carimbo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "logotipo_ficheiro_id")
    private Ficheiro logotipo;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "atualizado_por_id")
    private Usuario atualizadoPor;
}
