package com.insutec.gestao_estagios.empresas.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.ZonedDateTime;

@Getter
@Setter
@Entity
@Table(
        name = "convites_empresas",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_convite_empresa",
                        columnNames = "empresa_id"
                )
        }
)
public class ConviteEmpresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String token;

    @Column(name = "data_expiracao", nullable = false)
    private ZonedDateTime dataExpiracao;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "empresa_id",
            nullable = false,
            unique = true
    )
    private Empresa empresa;

    public ConviteEmpresa() {
    }

    public ConviteEmpresa(
            String token,
            ZonedDateTime dataExpiracao,
            Empresa empresa) {

        this.token = token;
        this.dataExpiracao = dataExpiracao;
        this.empresa = empresa;
    }
}