package com.insutec.gestao_estagios.documentos.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Um passo na vida de um documento institucional: carregado, confirmado, contestado ou substituído. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "documento_ocorrencia")
public class DocumentoOcorrencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "documento_id", nullable = false)
    private DocumentoEstudante documento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoOcorrencia tipo;

    @Column(length = 1000)
    private String mensagem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_usuario_id")
    private Usuario autor;

    @Column(name = "ocorrido_em", nullable = false)
    private Instant ocorridoEm;

    public DocumentoOcorrencia(DocumentoEstudante documento, TipoOcorrencia tipo, String mensagem, Usuario autor) {
        this.documento = documento;
        this.tipo = tipo;
        this.mensagem = mensagem;
        this.autor = autor;
        this.ocorridoEm = Instant.now();
    }
}
