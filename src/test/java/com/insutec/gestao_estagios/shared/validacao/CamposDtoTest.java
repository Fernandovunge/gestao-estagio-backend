package com.insutec.gestao_estagios.shared.validacao;

import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.competencias.dto.NovaCompetenciaRequest;
import com.insutec.gestao_estagios.empresas.dto.AtualizarEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.MinhaEmpresaRequest;
import com.insutec.gestao_estagios.empresas.dto.RegistrarEmpresaRequest;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarPerfilRequest;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelRequest;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoRequest;
import com.insutec.gestao_estagios.identity.dto.CriarContaRequest;
import com.insutec.gestao_estagios.identity.dto.MeusDadosRequest;
import com.insutec.gestao_estagios.identity.dto.PedidoEmailRequest;
import com.insutec.gestao_estagios.orientadores.dto.CriarOrientadorRequest;
import com.insutec.gestao_estagios.orientadores.dto.EditarOrientadorRequest;
import com.insutec.gestao_estagios.supervisores.dto.CriarSupervisorRequest;
import com.insutec.gestao_estagios.supervisores.dto.EditarSupervisorRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada formulário aplica as regras de {@link Regras} aos campos certos (spec 2026-12-13). */
class CamposDtoTest {

    private static jakarta.validation.ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void criar() {
        fabrica = Validation.buildDefaultValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void fechar() {
        fabrica.close();
    }

    private static Set<String> mensagens(Object dto) {
        return validador.validate(dto).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @Test
    void registoDeEstudante() {
        assertThat(mensagens(new ResgistroEstudanteRequest("Ana Lopes", "ana@insutec.ao", "EISI26001", 2L, (short) 4, null, null, null, null, null, null, null))).isEmpty();
        assertThat(mensagens(new ResgistroEstudanteRequest("Carlos Junior 123", "1223@insutec.ao", "1234", 2L, (short) 4, null, null, null, null, null, null, null)))
                .contains(Regras.MSG_NOME_PESSOA, Regras.MSG_EMAIL_INICIO, Regras.MSG_NUMERO_ESTUDANTE);
    }

    @Test
    void registoDeEstudanteComDadosOpcionais() {
        assertThat(mensagens(new ResgistroEstudanteRequest("Ana Lopes", "ana@insutec.ao", "EISI26001", 2L, (short) 4,
                "923456789", "000123456LA042", "EISI-4A", null, "Maria Lopes", "Mãe", "923456780"))).isEmpty();
        assertThat(mensagens(new ResgistroEstudanteRequest("Ana Lopes", "ana@insutec.ao", "EISI26001", 2L, (short) 4,
                "12", "123", "#@€@%@^", null, "Aghahwhwhwbwbwbwbb", "123", "45"))).hasSize(5)
                .contains(Regras.MSG_TURMA, Regras.MSG_NOME_PESSOA, Regras.MSG_PARENTESCO);
    }

    @Test
    void coordenacaoAtualizaEstudante() {
        assertThat(mensagens(new AtualizarEstudanteRequest("Fernando Vunge", 2L, (short) 4, "923456789", null, "EISI-4A",
                null, "Maria Vunge", "Mãe", "923456780"))).isEmpty();
        assertThat(mensagens(new AtualizarEstudanteRequest("Fernando Vunge", 2L, (short) 4, null, null, "#@€@%@^",
                null, "Aghahwhwhwbwbwbwbb", null, null)))
                .contains(Regras.MSG_TURMA, Regras.MSG_NOME_PESSOA);
    }

    @Test
    void meusDadosContactoDeEmergencia() {
        assertThat(mensagens(new MeusDadosRequest(null, null, "", null, null))).isEmpty();
        assertThat(mensagens(new MeusDadosRequest(null, null, "Aghahwhwhwbwbwbwbb", null, null))).contains(Regras.MSG_NOME_PESSOA);
    }

    @Test
    void perfilDoEstudante() {
        assertThat(mensagens(new AtualizarPerfilRequest("", "", null, null, null, null, null, null))).isEmpty();
        assertThat(mensagens(new AtualizarPerfilRequest("hvh", "LDA", null, null, null, null, null, null)))
                .contains(Regras.MSG_RESUMO, Regras.MSG_LOCALIZACAO);
    }

    @Test
    void competencias() {
        assertThat(mensagens(new CompetenciaNivelRequest("C++", 3))).isEmpty();
        assertThat(mensagens(new CompetenciaNivelRequest("#@€", 3))).contains(Regras.MSG_COMPETENCIA);
        assertThat(mensagens(new NovaCompetenciaRequest("123"))).contains(Regras.MSG_COMPETENCIA);
    }

    @Test
    void contasDePessoas() {
        String n = Regras.MSG_NOME_PESSOA, e = Regras.MSG_EMAIL_INICIO;
        assertThat(mensagens(new CriarContaRequest("1313u3ou3o", "1a@x.ao"))).contains(n, e);
        assertThat(mensagens(new CriarOrientadorRequest("Prof 1", "9prof@x.ao", null))).contains(n, e);
        assertThat(mensagens(new EditarOrientadorRequest("Prof 1", null, null))).contains(n);
        assertThat(mensagens(new CriarSupervisorRequest("Sup 1", "9sup@x.ao", null, null))).contains(n, e);
        assertThat(mensagens(new EditarSupervisorRequest("Sup 1", null, null, null, null))).contains(n);
        assertThat(mensagens(new CoordenadorCursoRequest("Coord 1", "9c@x.ao", null, "Coordenador", List.of(1L)))).contains(n, e);
        assertThat(mensagens(new PedidoEmailRequest("1novo@x.ao"))).contains(e);
        assertThat(mensagens(new CriarContaRequest("Helena Matias", "helena@insutec.ao"))).isEmpty();
    }

    @Test
    void empresas() {
        assertThat(mensagens(new RegistrarEmpresaRequest("3M Angola, Lda", "5417100009", "3m@x.ao", "abc", null, null, null, "x")))
                .contains(Regras.MSG_EMAIL_INICIO, Telefone.MENSAGEM).doesNotContain(Regras.MSG_NOME_PESSOA);
        assertThat(mensagens(new AtualizarEmpresaRequest("Kianda Tech, Lda", "1k@x.ao", null, null, null, null, null,
                "Rep 1", null, null))).contains(Regras.MSG_EMAIL_INICIO, Regras.MSG_NOME_PESSOA);
        assertThat(mensagens(new MinhaEmpresaRequest(null, null, null, null, "Rep 1", null, null, null)))
                .contains(Regras.MSG_NOME_PESSOA);
    }

    @Test
    void responsavelDoEstagioExterno() {
        PedidoExternoRequest p = new PedidoExternoRequest("Empresa X", "5000000000", "geral@x.ao", null, null, null,
                "Resp 1", null, null, true, null, null, null);
        assertThat(mensagens(p)).contains(Regras.MSG_NOME_PESSOA);
    }

    @Test
    void cargosSetoresEOutrosTextosSoComLetras() {
        assertThat(mensagens(new CriarSupervisorRequest("Ana Lopes", "ana@x.ao", "123", null))).contains(Regras.MSG_CARGO);
        assertThat(mensagens(new EditarSupervisorRequest("Ana Lopes", "abc123", null, "456", "789")))
                .contains(Regras.MSG_CARGO, Regras.MSG_DEPARTAMENTO, Regras.MSG_FORMACAO);
        assertThat(mensagens(new MinhaEmpresaRequest(null, null, null, null, null, "12", "34", null)))
                .contains(Regras.MSG_CARGO, Regras.MSG_SETOR);
        assertThat(mensagens(new RegistrarEmpresaRequest("Kianda Tech, Lda", "5417100009", "geral@kianda.ao", null, null, "99", null, "x")))
                .contains(Regras.MSG_SETOR);
        assertThat(mensagens(new CoordenadorCursoRequest("Ana Lopes", "ana@x.ao", null, "1", List.of(1L)))).contains(Regras.MSG_CARGO);
        assertThat(mensagens(new MeusDadosRequest(null, "123", null, "9", null))).contains(Regras.MSG_FORMACAO, Regras.MSG_PARENTESCO);
        assertThat(mensagens(new CriarOrientadorRequest("Ana Lopes", "ana@x.ao", "42"))).contains(Regras.MSG_DEPARTAMENTO);
        assertThat(mensagens(new EditarOrientadorRequest("Ana Lopes", null, "7"))).contains(Regras.MSG_AREA);
        assertThat(mensagens(new PedidoExternoRequest("Empresa X", "5000000000", "geral@x.ao", null, "1", null,
                null, "2", null, true, null, null, null))).contains(Regras.MSG_SETOR, Regras.MSG_CARGO);
        assertThat(mensagens(new EditarSupervisorRequest("Ana Lopes", "Técnica de Redes", null, "TI", "Engenharia Informática"))).isEmpty();
    }
}
