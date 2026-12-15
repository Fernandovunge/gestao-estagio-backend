package com.insutec.gestao_estagios.vagas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.service.PlanoModeloService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.PlanoBaseResumo;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.service.PlanoBaseVaga;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.vagas.service.EdicaoVagaService;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** O Plano Base mostrado na vaga, antes da seleção, sem alterações silenciosas (spec 2026-11-16 §3). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
@RecordApplicationEvents
class PlanoBaseVagaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_base_vaga";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private PlanoModeloService modelos;
    @Autowired private PlanoBaseVaga planoBase;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEvents eventos;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private VagaService vagas;
    @Autowired private EdicaoVagaService edicao;
    @Autowired private tools.jackson.databind.ObjectMapper json;

    private Authentication empresa;
    private Authentication outra;
    private int seq;

    @BeforeEach
    void preparar() {
        empresa = autenticacao(empresa("A"), "EMPRESA");
        outra = autenticacao(empresa("B"), "EMPRESA");
    }

    private long empresa(String letra) {
        long usuario = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, now(), now()) returning id""", Long.class,
                "Empresa " + letra, "pbv" + letra + System.nanoTime() + "@x.ao");
        jdbc.update("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, usuario_responsavel_id,
                                     criado_em, atualizado_em)
                values (?, ?, ?, 'APROVADA', true, ?, now(), now())""",
                "Empresa " + letra, "NIF" + usuario, "pbv" + usuario + "@x.ao", usuario);
        return usuario;
    }

    private long empresaId(Authentication a) {
        return jdbc.queryForObject("select id from empresa where usuario_responsavel_id = ?", Long.class,
                Long.valueOf(a.getName()));
    }

    private long vaga(Authentication a, String estado) {
        return jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura,
                                  estado, data_publicacao)
                values (?, 'Estágio web', 'Descrição', 'Informática', 'PRESENCIAL', current_date + 30, ?, now())
                returning id""", Long.class, empresaId(a), estado);
    }

    /** Publica por SQL e esquece o que o JPA tinha em memória (o teste corre numa só transação). */
    private void publicar(long vagaId) {
        em.flush();
        jdbc.update("update vaga set estado = 'PUBLICADA' where id = ?", vagaId);
        em.clear();
    }

    private void candidato(long vagaId) {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Ana', ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class,
                "ana" + (++seq) + System.nanoTime() + "@x.ao", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "N" + id, inst);
        jdbc.update("insert into candidatura (vaga_id, estudante_id, estado) values (?, ?, 'SUBMETIDA')", vagaId, id);
    }

    private static PlanoModeloRequest.Item item(String titulo, int dia, String orientacoes) {
        return new PlanoModeloRequest.Item(titulo, "Descrição", "f1", null, List.of("Java"), orientacoes,
                1, dia, "Resultado de " + titulo, "Critério", "Código");
    }

    private static PlanoModeloRequest pedido(String nome, String objetivo, PlanoModeloRequest.Item... itens) {
        return new PlanoModeloRequest(nome, "Engenharia", "presencial", objetivo, List.of("Aprender Spring"),
                List.of(), List.of("Java"), List.of(new PlanoModeloRequest.Fase("f1", "Integração", null)),
                List.of(itens));
    }

    private PlanoModeloResponse modelo(Authentication a, String nome) {
        return modelos.criar(pedido(nome, "Participar numa aplicação real.", item("API REST", 20, "Passos")), a);
    }

    private long avisos() {
        return eventos.stream(VagaAlterada.class).count();
    }

    @Test
    void vagaComPlanoBaseMostraResumoSemPrazos() {
        PlanoModeloResponse m = modelo(empresa, "Web");
        long v = vaga(empresa, "RASCUNHO");

        VagaResponse r = planoBase.definir(v, m.id(), empresa);

        PlanoBaseResumo p = r.planoBase();
        assertThat(p.modeloId()).isEqualTo(m.id());
        assertThat(p.objetivoGeral()).isEqualTo("Participar numa aplicação real.");
        assertThat(p.objetivosEspecificos()).containsExactly("Aprender Spring");
        assertThat(p.competencias()).containsExactly("Java");
        assertThat(p.fases()).singleElement().satisfies(f -> {
            assertThat(f.nome()).isEqualTo("Integração");
            assertThat(f.atividades()).singleElement().satisfies(a -> {
                assertThat(a.titulo()).isEqualTo("API REST");
                assertThat(a.resultadoEsperado()).isEqualTo("Resultado de API REST");
            });
        });
    }

    @Test
    void planoDeOutraEmpresaOuInativoOuIncompletoRecusado() {
        long v = vaga(empresa, "RASCUNHO");
        PlanoModeloResponse alheio = modelo(outra, "Alheio");
        PlanoModeloResponse incompleto = modelos.criar(new PlanoModeloRequest("Rascunho", List.of()), empresa);
        PlanoModeloResponse inativo = modelo(empresa, "Inativo");
        modelos.desativar(inativo.id(), empresa);

        for (Long id : List.of(alheio.id(), incompleto.id(), inativo.id())) {
            assertThatThrownBy(() -> planoBase.definir(v, id, empresa))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessage("Escolha um Plano Base ativo e completo da sua empresa.");
        }
    }

    @Test
    void trocarOuRetirarPlanoBaseNumaVagaComCandidatosNaoEhCritico() {
        // O candidato já não vê o Plano Base (spec 2026-11-20): trocar não pede confirmação nem avisa ninguém.
        PlanoModeloResponse m1 = modelo(empresa, "Um");
        PlanoModeloResponse m2 = modelo(empresa, "Dois");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m1.id(), empresa);
        publicar(v);
        candidato(v);

        assertThat(planoBase.definir(v, m2.id(), empresa).planoBase().modeloId()).isEqualTo(m2.id());
        assertThat(planoBase.definir(v, null, empresa).planoBase()).isNull();
        assertThat(avisos()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id = ?", Long.class, v)).isZero();
    }

    @Test
    void alterarModeloUsadoPorVagasComCandidatosNaoPedeConfirmacao() {
        PlanoModeloResponse m = modelo(empresa, "Usado");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), empresa);
        publicar(v);
        candidato(v);

        modelos.atualizar(m.id(), pedido("Usado", "Outro objetivo geral.", item("API REST", 25, "Outros passos")), empresa);

        assertThat(avisos()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id = ?", Long.class, v)).isZero();
    }

    @Test
    void modeloUsadoEmVagaPublicadaContinuaATerDeFicarCompleto() {
        PlanoModeloResponse m = modelo(empresa, "Completo");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), empresa);
        publicar(v);

        assertThatThrownBy(() -> modelos.atualizar(m.id(), pedido("Completo", null, item("API REST", 25, "Passos")), empresa))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageStartingWith("O plano é mostrado em vagas publicadas e ficaria incompleto:");
    }

    @Test
    void asRespostasPublicasDaVagaNaoTrazemOPlanoBase() throws Exception {
        PlanoModeloResponse m = modelo(empresa, "Interno");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), empresa);
        publicar(v);

        VagaResponse publica = vagas.obterVagaPublicada(v);
        assertThat(publica.planoBase()).isNull();
        assertThat(json.writeValueAsString(publica)).doesNotContain("planoBase");
        assertThat(vagas.listarVagasPublicadas(org.springframework.data.domain.PageRequest.of(0, 50)).getContent())
                .filteredOn(x -> x.id() == v).singleElement().satisfies(x -> assertThat(x.planoBase()).isNull());
        assertThat(edicao.obterMinha(v, empresa).planoBase().modeloId()).isEqualTo(m.id());
    }

    @Test
    void umPedidoComUmCampoQueNaoExisteERecusado() {
        assertThatThrownBy(() -> json.readValue("{\"nome\":\"Web\",\"descricao\":\"Antiga.\"}", PlanoModeloRequest.class))
                .isInstanceOf(tools.jackson.databind.exc.UnrecognizedPropertyException.class)
                .hasMessageContaining("descricao");
    }
}
