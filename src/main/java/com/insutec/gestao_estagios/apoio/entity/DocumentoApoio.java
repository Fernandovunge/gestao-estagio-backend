package com.insutec.gestao_estagios.apoio.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Documento que a coordenação publica (regulamento, modelo do relatório, …) para os destinatários escolhidos. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "documento_apoio")
public class DocumentoApoio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instituicao_id", nullable = false)
    private Instituicao instituicao;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(length = 500)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ficheiro_id", nullable = false)
    private Ficheiro ficheiro;

    @Column(name = "para_estudantes", nullable = false)
    private boolean paraEstudantes;

    @Column(name = "para_orientadores", nullable = false)
    private boolean paraOrientadores;

    @Column(name = "para_supervisores", nullable = false)
    private boolean paraSupervisores;

    @Column(nullable = false)
    private boolean ativo = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publicado_por_id")
    private Usuario publicadoPor;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @PrePersist
    void aoCriar() {
        criadoEm = Instant.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = Instant.now();
    }
}
