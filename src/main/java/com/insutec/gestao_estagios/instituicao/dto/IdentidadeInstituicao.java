package com.insutec.gestao_estagios.instituicao.dto;

/**
 * O que as páginas (também as públicas) precisam para mostrar a marca da instituição.
 * {@code logotipo} é a versão do logótipo (muda a cada troca, para o navegador não usar o antigo); null = sem logótipo.
 */
public record IdentidadeInstituicao(Long logotipo) {
}
