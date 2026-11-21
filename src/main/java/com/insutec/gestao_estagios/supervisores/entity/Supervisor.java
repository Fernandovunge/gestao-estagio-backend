package com.insutec.gestao_estagios.supervisores.entity;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "supervisor")
public class Supervisor {

    @Id
    @Column(name = "usuario_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @Column(length = 120)
    private String cargo;

    /** Departamento ou área dentro da empresa (spec 2026-11-21). O telefone está na conta. */
    @Column(length = 100)
    private String departamento;

    /** Formação ou área profissional. */
    @Column(length = 150)
    private String formacao;
}
