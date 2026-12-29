package com.insutec.gestao_estagios.instituicao;

import com.insutec.gestao_estagios.instituicao.dto.ContactosInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.NomeInstituicao;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DadosInstituicaoValidacaoTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private List<String> erros(Object o) {
        return validador.validate(o).stream().map(ConstraintViolation::getMessage).sorted().toList();
    }

    @Test
    void nomeESiglaValidos() {
        assertThat(erros(new NomeInstituicao("Instituto Superior Politécnico de Ciências e Tecnologias", "INSUTEC"))).isEmpty();
    }

    @Test
    void nomeESiglaObrigatoriosESoComLetras() {
        assertThat(erros(new NomeInstituicao(" ", ""))).containsExactly(
                "Escreva a sigla da instituição.", "Escreva o nome da instituição.");
        assertThat(erros(new NomeInstituicao("Instituto 2000", "INS2"))).containsExactly(
                "A sigla só pode ter letras (ex.: INSUTEC).", "O nome da instituição só pode ter letras, sem algarismos.");
    }

    @Test
    void contactosOpcionaisMasValidos() {
        assertThat(erros(new ContactosInstituicao(null, null, null))).isEmpty();
        assertThat(erros(new ContactosInstituicao("", "", ""))).isEmpty();
        assertThat(erros(new ContactosInstituicao("estagios@insutec.ao", "+244 923 456 789", "Luanda"))).isEmpty();
        assertThat(erros(new ContactosInstituicao("1estagios@insutec.ao", "92345", "x".repeat(201)))).containsExactly(
                "A morada pode ter até 200 caracteres.",
                "O email tem de começar por uma letra.",
                "O telefone deve ter 9 dígitos e começar por 9 ou 2 (pode ter +244).");
        assertThat(erros(new ContactosInstituicao("sem-arroba", null, null))).containsExactly("Indique um email válido.");
    }
}
