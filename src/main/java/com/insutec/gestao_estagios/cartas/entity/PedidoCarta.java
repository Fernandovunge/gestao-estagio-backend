package com.insutec.gestao_estagios.cartas.entity;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Um pedido de carta de estágio (spec 2026-12-06, secção 5). Ao ser assinado guarda cópias do estudante, do curso e do
 * signatário, o número, o código de verificação e o PDF emitido.
 */
@Getter
@Setter
@Entity
@Table(name = "pedido_carta")
public class PedidoCarta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudante_id", nullable = false)
    private Estudante estudante;

    @Column(nullable = false, length = 150)
    private String entidade;

    @Column(name = "entidade_chave", nullable = false, length = 150)
    private String entidadeChave;

    @Column(nullable = false, length = 200)
    private String destinatario;

    @Column(length = 500)
    private String nota;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCarta estado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "orientador_id")
    private Orientador orientador;

    @Column(length = 500)
    private String motivo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triado_por_id")
    private Usuario triadoPor;

    @Column(name = "triado_em")
    private Instant triadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assinado_por_id")
    private CoordenadorCurso assinadoPor;

    @Column(name = "assinado_em")
    private Instant assinadoEm;

    @Column(name = "estudante_nome", length = 150)
    private String estudanteNome;

    @Column(name = "curso_nome", length = 150)
    private String cursoNome;

    @Column(name = "signatario_titulo", length = 30)
    private String signatarioTitulo;

    @Column(name = "signatario_nome", length = 150)
    private String signatarioNome;

    @Column(name = "signatario_cargo", length = 150)
    private String signatarioCargo;

    @Column(length = 20)
    private String numero;

    @Column(length = 14)
    private String codigo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pdf_ficheiro_id")
    private Ficheiro pdf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ano_letivo_id")
    private AnoLetivo anoLetivo;

    @Column(name = "valida_ate")
    private LocalDate validaAte;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anulado_por_id")
    private Usuario anuladoPor;

    @Column(name = "anulado_em")
    private Instant anuladoEm;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Version
    private Long versao;
}
