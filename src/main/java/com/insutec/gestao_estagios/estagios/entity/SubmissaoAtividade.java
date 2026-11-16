package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Uma entrega do estagiário; nunca é alterada por ele. A decisão do supervisor fica aqui. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "atividade_submissao")
public class SubmissaoAtividade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "atividade_id", nullable = false)
    private Atividade atividade;

    @Column(nullable = false)
    private int numero;

    @Column(nullable = false, length = 4000)
    private String descricao;

    @Column(name = "submetida_em", nullable = false)
    private Instant submetidaEm;

    @ManyToMany
    @JoinTable(name = "atividade_anexo",
            joinColumns = @JoinColumn(name = "submissao_id"),
            inverseJoinColumns = @JoinColumn(name = "ficheiro_id"))
    @OrderBy("id")
    private List<Ficheiro> anexos = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DecisaoAtividade decisao;

    @Column(length = 1000)
    private String comentario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decidida_por_id")
    private Usuario decididaPor;

    @Column(name = "decidida_em")
    private Instant decididaEm;
}
