package com.insutec.gestao_estagios.instituicao.dto;

import com.insutec.gestao_estagios.instituicao.entity.Instituicao;

/**
 * O que qualquer pessoa vê da instituição (sem sessão): o nome, a sigla, os contactos e a versão do logótipo
 * ({@code logotipo}: o id do ficheiro, que muda a cada troca; null se não há).
 */
public record IdentidadeInstituicao(Long logotipo, String nome, String sigla, String email, String telefone, String morada) {

    public static IdentidadeInstituicao de(Instituicao i) {
        return new IdentidadeInstituicao(i.getLogotipo() == null ? null : i.getLogotipo().getId(), i.getNome(), i.getSigla(),
                i.getEmailContacto(), i.getTelefone(), i.getMorada());
    }
}
