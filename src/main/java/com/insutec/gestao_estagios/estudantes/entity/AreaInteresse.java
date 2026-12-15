package com.insutec.gestao_estagios.estudantes.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/** Área que um estudante pode escolher como interesse profissional (critério CC04 da compatibilidade). */
@Getter
@Entity
@Table(name = "area_interesse")
public class AreaInteresse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String nome;

    protected AreaInteresse() {
    }

    public AreaInteresse(Long id, String nome) {
        this.id = id;
        this.nome = nome;
    }
}
