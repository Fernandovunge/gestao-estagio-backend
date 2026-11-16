package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.controller.PlanoModeloController;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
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

    // ---------- Plano Base ajustado ao documento de estruturação (spec 2026-11-16) ----------

    private static PlanoModeloRequest.Item completo(String titulo, String fase, int diaInicio, int dia) {
        return new PlanoModeloRequest.Item(titulo, "Descrição de " + titulo, fase, null, "Objetivo de " + titulo,
                List.of("Java"), "1. Analisar · 2. Fazer", diaInicio, dia, "Supervisor técnico",
                "Resultado de " + titulo, "Critério de " + titulo, "Código e relatório");
    }

    private static PlanoModeloRequest base(String nome, List<PlanoModeloRequest.Fase> fases, PlanoModeloRequest.Item... itens) {
        return new PlanoModeloRequest(nome, "Plano base.", "Engenharia de Software", "presencial, 8 h/dia",
                "Participar no desenvolvimento de uma aplicação web real.", List.of("Aprender Spring", "Escrever testes"),
                List.of(), List.of("Java", "Git"), fases, List.of(itens), null);
    }

    private long vagaPublicadaCom(long modeloId) {
        long empresaId = jdbc.queryForObject("select empresa_id from plano_modelo where id = ?", Long.class, modeloId);
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura,
                                  estado, data_publicacao, plano_modelo_id)
                values (?, 'Estágio web', 'Descrição', 'Informática', 'PRESENCIAL', current_date + 30, 'PUBLICADA', now(), ?)
                returning id""", Long.class, empresaId, modeloId);
    }

    @Test
    void gravaEnquadramentoObjetivosCompetenciasEFases() {
        var fases = List.of(new PlanoModeloRequest.Fase("f1", "Integração e familiarização", "Conhecer a organização"),
                new PlanoModeloRequest.Fase("f2", "Execução orientada", null));
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(base("Web completo", fases,
                completo("Conhecer a equipa", "f1", 1, 3), completo("API REST", "f2", 6, 20), completo("Sem fase", null, 1, 30)), empresaA));

        assertThat(m.departamento()).isEqualTo("Engenharia de Software");
        assertThat(m.regime()).isEqualTo("presencial, 8 h/dia");
        assertThat(m.objetivosEspecificos()).containsExactly("Aprender Spring", "Escrever testes");
        assertThat(m.competencias()).containsExactlyInAnyOrder("Java", "Git");
        assertThat(m.fases()).extracting(PlanoModeloResponse.Fase::nome)
                .containsExactly("Integração e familiarização", "Execução orientada");
        PlanoModeloResponse.Item api = m.atividades().get(1);
        assertThat(api.faseId()).isEqualTo(m.fases().get(1).id());
        assertThat(api.diaInicio()).isEqualTo(6);
        assertThat(api.resultadoEsperado()).isEqualTo("Resultado de API REST");
        assertThat(api.criterioConclusao()).isEqualTo("Critério de API REST");
        assertThat(api.competencias()).containsExactly("Java");
        assertThat(m.atividades().get(2).faseId()).isNull();
        assertThat(m.completo()).isTrue();
        assertThat(m.avisos()).isEmpty();
    }

    @Test
    void codigoPorOmissaoA01PelaOrdem() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(base("Códigos", List.of(),
                completo("Um", null, 1, 3), completo("Dois", null, 1, 5)), empresaA));

        assertThat(m.atividades()).extracting(PlanoModeloResponse.Item::codigo).containsExactly("A01", "A02");

        var repetido = new PlanoModeloRequest.Item("Três", null, null, "A01", null, List.of(), null, null, 9, null, "r", "c", null);
        assertThatThrownBy(() -> comoEmpresa(empresaA, () -> controller.atualizar(m.id(),
                base("Códigos", List.of(), completo("Um", null, 1, 3), repetido), empresaA)))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O código «A01» repete-se no plano.");
    }

    @Test
    void rascunhoSemAtividadesGravaComAvisos() {
        var r = new PlanoModeloRequest("Rascunho", null, null, null, null, List.of(), List.of(), List.of(), List.of(),
                List.of(), null);
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(r, empresaA));

        assertThat(m.completo()).isFalse();
        assertThat(m.avisos()).contains("Falta o objetivo geral.", "O plano não tem atividades.");
    }

    @Test
    void avisosDeConsistencia() {
        var fases = List.of(new PlanoModeloRequest.Fase("f1", "Vazia", null));
        var semResultado = new PlanoModeloRequest.Item("Incompleta", null, null, null, null, List.of(), null, null, 5, null,
                null, null, null);
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(base("Avisos", fases, semResultado), empresaA));

        assertThat(m.completo()).isFalse();
        assertThat(m.avisos()).containsExactlyInAnyOrder("A atividade «Incompleta» não tem resultado esperado.",
                "A atividade «Incompleta» não tem critério de conclusão.", "A fase «Vazia» não tem atividades.");
    }

    @Test
    void diaInicioDepoisDoPrazoRecusado() {
        assertThatThrownBy(() -> comoEmpresa(empresaA, () -> controller.criar(base("Dias", List.of(),
                completo("Ao contrário", null, 9, 5)), empresaA)))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O dia de início não pode ser depois do prazo.");
    }

    @Test
    void planoUsadoEmVagaPublicadaNaoDesativa() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(base("Usado", List.of(), completo("Um", null, 1, 3)), empresaA));
        vagaPublicadaCom(m.id());

        assertThatThrownBy(() -> comoEmpresa(empresaA, () -> controller.desativar(m.id(), empresaA)))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Este plano está a ser usado em vagas publicadas.");
        assertThat(comoEmpresa(empresaA, () -> controller.obter(m.id(), empresaA)).vagas())
                .extracting(PlanoModeloResponse.VagaRef::titulo).containsExactly("Estágio web");
    }

    @Test
    void planoUsadoEmVagaPublicadaTemDeFicarCompleto() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(base("Usado 2", List.of(), completo("Um", null, 1, 3)), empresaA));
        vagaPublicadaCom(m.id());
        var semCriterio = new PlanoModeloRequest.Item("Um", null, null, null, null, List.of(), null, null, 3, null, "r", null, null);

        assertThatThrownBy(() -> comoEmpresa(empresaA, () -> controller.atualizar(m.id(), base("Usado 2", List.of(), semCriterio), empresaA)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageStartingWith("O plano é mostrado em vagas publicadas e ficaria incompleto:")
                .hasMessageContaining("A atividade «Um» não tem critério de conclusão.");
    }

    @Test
    void modeloAntigoSemFasesContinuaValido() {
        PlanoModeloResponse m = comoEmpresa(empresaA, () -> controller.criar(pedido("Antigo", item("Ambiente", 3)), empresaA));

        assertThat(m.fases()).isEmpty();
        assertThat(m.atividades()).singleElement().satisfies(a -> {
            assertThat(a.codigo()).isEqualTo("A01");
            assertThat(a.faseId()).isNull();
        });
    }
}
