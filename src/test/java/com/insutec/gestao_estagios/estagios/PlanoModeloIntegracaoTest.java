package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.controller.PlanoModeloController;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Modelos de plano de atividades da empresa (spec 2026-11-15). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class PlanoModeloIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_modelo";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private PlanoModeloController controller;
    @Autowired private JdbcTemplate jdbc;

    private Authentication empresaA;
    private Authentication empresaB;

    @BeforeEach
    void preparar() {
        empresaA = autenticacao(empresa("A"), "EMPRESA");
        empresaB = autenticacao(empresa("B"), "EMPRESA");
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    /** Cria a empresa e o utilizador responsável; devolve o id do utilizador. */
    private long empresa(String letra) {
        long usuario = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, now(), now()) returning id""", Long.class,
                "Empresa " + letra, "emp" + letra + "@x.ao");
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id,
                                     criado_em, atualizado_em)
                values (?, ?, ?, 'APROVADA', true, ?, now(), now())""",
                "Empresa " + letra, "50000000" + letra.charAt(0), "emp" + letra + "@x.ao", usuario);
        return usuario;
    }

    private PlanoModeloResponse comoEmpresa(Authentication a, java.util.function.Supplier<PlanoModeloResponse> acao) {
        SecurityContextHolder.getContext().setAuthentication(a);
        return acao.get();
    }

    private static PlanoModeloRequest pedido(String nome, PlanoModeloRequest.Item... itens) {
        return new PlanoModeloRequest(nome, "Plano base.", List.of(itens));
    }

    private static PlanoModeloRequest.Item item(String titulo, int dia) {
        return new PlanoModeloRequest.Item(titulo, "Descrição de " + titulo, dia);
    }

    @Test
    void criaEListaSoOsDaEmpresa() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(
                pedido("Web — 8 semanas", item("Ambiente", 5), item("Login", 12)), empresaA));
        comoEmpresa(empresaB, () -> controller.criar(pedido("Outro", item("X", 1)), empresaB));

        assertThat(m.atividades()).extracting(PlanoModeloResponse.Item::titulo).containsExactly("Ambiente", "Login");
        assertThat(m.atividades()).extracting(PlanoModeloResponse.Item::ordem).containsExactly(1, 2);
        assertThat(m.ativo()).isTrue();
        SecurityContextHolder.getContext().setAuthentication(empresaA);
        assertThat(controller.listar(null, empresaA)).extracting(PlanoModeloResponse::nome).containsExactly("Web — 8 semanas");
    }

    @Test
    void editarSubstituiAsAtividades() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(
                pedido("Web", item("Ambiente", 5), item("Login", 12)), empresaA));

        PlanoModeloResponse editado = controller.atualizar(m.id(), pedido("Web", item("Testes", 20)), empresaA);

        assertThat(editado.atividades()).extracting(PlanoModeloResponse.Item::titulo).containsExactly("Testes");
        assertThat(editado.atividades().getFirst().diaPrazo()).isEqualTo(20);
    }

    @Test
    void nomeRepetidoEntreAtivosDa409() {
        comoEmpresa(empresaA, () -> controller.criar(pedido("Web", item("A", 1)), empresaA));

        assertThatThrownBy(() -> controller.criar(pedido("WEB", item("B", 1)), empresaA))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe um modelo ativo com este nome.");
    }

    @Test
    void reativarComNomeEmUsoDa409() {
        PlanoModeloResponse antigo = comoEmpresa(empresaA, () -> controller.criar(pedido("Web", item("A", 1)), empresaA));
        controller.desativar(antigo.id(), empresaA);
        controller.criar(pedido("web", item("B", 1)), empresaA);

        assertThatThrownBy(() -> controller.ativar(antigo.id(), empresaA))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe um modelo ativo com este nome.");
    }

    @Test
    void listarFiltraPorAtivo() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(pedido("Web", item("A", 1)), empresaA));
        controller.criar(pedido("Gestão", item("B", 1)), empresaA);
        controller.desativar(m.id(), empresaA);

        assertThat(controller.listar(true, empresaA)).extracting(PlanoModeloResponse::nome).containsExactly("Gestão");
        assertThat(controller.listar(false, empresaA)).extracting(PlanoModeloResponse::nome).containsExactly("Web");
    }

    @Test
    void modeloDeOutraEmpresaDa404() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(pedido("Web", item("A", 1)), empresaA));
        SecurityContextHolder.getContext().setAuthentication(empresaB);

        assertThatThrownBy(() -> controller.obter(m.id(), empresaB))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Modelo não encontrado.");
        assertThatThrownBy(() -> controller.atualizar(m.id(), pedido("X", item("A", 1)), empresaB))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void supervisorNaoAcede() {
        Authentication sup = autenticacao(999, "SUPERVISOR");
        SecurityContextHolder.getContext().setAuthentication(sup);

        assertThatThrownBy(() -> controller.listar(null, sup)).isInstanceOf(AuthorizationDeniedException.class);
    }
}
