package com.insutec.gestao_estagios.identity.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "papeis")
public class Papel {

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;

        @Column(name = "nome", nullable = false, unique = true, length = 40)
        private String nome;

        @Column(length = 200)
        private String descricao;

        protected Papel() {
        }

    }
