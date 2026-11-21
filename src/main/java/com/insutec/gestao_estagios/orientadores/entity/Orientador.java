package com.insutec.gestao_estagios.orientadores.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "orientador")
public class Orientador {

    @Id
    @Column(name = "usuario_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(length = 120)
    private String departamento;

    /** Ajuda a coordenação a atribuir o orientador certo (spec 2026-11-21). */
    @Column(name = "area_especialidade", length = 150)
    private String areaEspecialidade;
}
