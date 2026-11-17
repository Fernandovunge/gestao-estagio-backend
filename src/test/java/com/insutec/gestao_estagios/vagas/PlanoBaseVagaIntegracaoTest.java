package com.insutec.gestao_estagios.vagas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.service.PlanoModeloService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.PlanoBaseResumo;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import com.insutec.gestao_estagios.vagas.service.AlteracoesCriticasException;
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
        return new PlanoModeloRequest.Item(titulo, "Descrição", "f1", null, "Objetivo", List.of("Java"), orientacoes,
                1, dia, "Supervisor", "Resultado de " + titulo, "Critério", "Código");
    }

    private static PlanoModeloRequest pedido(String nome, String objetivo, Boolean confirmar, PlanoModeloRequest.Item... itens) {
        return new PlanoModeloRequest(nome, null, "Engenharia", "presencial", objetivo, List.of("Aprender Spring"),
                List.of(), List.of("Java"), List.of(new PlanoModeloRequest.Fase("f1", "Integração", null)),
                List.of(itens), confirmar);
    }

    private PlanoModeloResponse modelo(Authentication a, String nome) {
        return modelos.criar(pedido(nome, "Participar numa aplicação real.", null, item("API REST", 20, "Passos")), a);
    }

    private long avisos() {
        return eventos.stream(VagaAlterada.class).count();
    }

    @Test
    void vagaComPlanoBaseMostraResumoSemPrazos() {
        PlanoModeloResponse m = modelo(empresa, "Web");
        long v = vaga(empresa, "RASCUNHO");

        VagaResponse r = planoBase.definir(v, m.id(), null, empresa);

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
        PlanoModeloResponse incompleto = modelos.criar(new PlanoModeloRequest("Rascunho", null, List.of()), empresa);
        PlanoModeloResponse inativo = modelo(empresa, "Inativo");
        modelos.desativar(inativo.id(), empresa);

        for (Long id : List.of(alheio.id(), incompleto.id(), inativo.id())) {
            assertThatThrownBy(() -> planoBase.definir(v, id, null, empresa))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessage("Escolha um Plano Base ativo e completo da sua empresa.");
        }
    }

    @Test
    void trocarPlanoBaseNumaVagaComCandidatosEhCritico() {
        PlanoModeloResponse m1 = modelo(empresa, "Um");
        PlanoModeloResponse m2 = modelo(empresa, "Dois");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m1.id(), null, empresa);
        publicar(v);
        candidato(v);

        assertThatThrownBy(() -> planoBase.definir(v, m2.id(), null, empresa))
                .isInstanceOfSatisfying(AlteracoesCriticasException.class,
                        e -> assertThat(e.getCamposCriticos()).containsExactly("planoBase"));

        planoBase.definir(v, m2.id(), true, empresa);
        assertThat(avisos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id = ? and campo = 'planoBase'",
                Long.class, v)).isEqualTo(1);
    }

    @Test
    void alterarModeloUsadoPorVagasComCandidatosPedeConfirmacao() {
        PlanoModeloResponse m = modelo(empresa, "Usado");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), null, empresa);
        publicar(v);
        candidato(v);

        // Só orientações e prazo mudam: o candidato não vê, não pede confirmação.
        modelos.atualizar(m.id(), pedido("Usado", "Participar numa aplicação real.", null, item("API REST", 25, "Outros passos")), empresa);
        assertThat(avisos()).isZero();

        assertThatThrownBy(() -> modelos.atualizar(m.id(),
                pedido("Usado", "Outro objetivo geral.", null, item("API REST", 25, "Outros passos")), empresa))
                .isInstanceOfSatisfying(AlteracoesCriticasException.class,
                        e -> assertThat(e.getCamposCriticos()).containsExactly("planoBase"));
        em.clear();   // num pedido real, a gravação recusada é desfeita
        modelos.atualizar(m.id(), pedido("Usado", "Outro objetivo geral.", true, item("API REST", 25, "Outros passos")), empresa);
        assertThat(avisos()).isEqualTo(1);
    }

    @Test
    void tresGravacoesNoMesmoDiaUmSoAvisoPorVaga() {
        PlanoModeloResponse m = modelo(empresa, "Partilhado");
        long v1 = vaga(empresa, "RASCUNHO");
        long v2 = vaga(empresa, "RASCUNHO");
        planoBase.definir(v1, m.id(), null, empresa);
        planoBase.definir(v2, m.id(), null, empresa);
        publicar(v1);
        publicar(v2);
        candidato(v1);
        candidato(v2);

        for (String objetivo : List.of("Objetivo 1.", "Objetivo 2.", "Objetivo 3.")) {
            modelos.atualizar(m.id(), pedido("Partilhado", objetivo, true, item("API REST", 20, "Passos")), empresa);
        }

        assertThat(avisos()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id in (?, ?) and campo = 'planoBase'",
                Long.class, v1, v2)).isEqualTo(6);
    }

    @Test
    void retirarPlanoBaseDeVagaPublicadaComCandidatosEhCritico() {
        PlanoModeloResponse m = modelo(empresa, "Retirar");
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), null, empresa);
        publicar(v);
        candidato(v);

        assertThatThrownBy(() -> planoBase.definir(v, null, null, empresa)).isInstanceOf(AlteracoesCriticasException.class);
        assertThat(planoBase.definir(v, null, true, empresa).planoBase()).isNull();
    }

    @Test
    void mudarSoONomeComCompetenciasPorOutraOrdemNaoEhCritico() {
        List<String> comp = List.of("Java", "Git", "SQL", "Docker");
        PlanoModeloRequest base = new PlanoModeloRequest("Ordem", "Descrição 1", "Engenharia", "presencial", "Objetivo.",
                List.of("Aprender"), List.of(), comp, List.of(new PlanoModeloRequest.Fase("f1", "Integração", null)),
                List.of(item("API REST", 20, "Passos")), null);
        PlanoModeloResponse m = modelos.criar(base, empresa);
        long v = vaga(empresa, "RASCUNHO");
        planoBase.definir(v, m.id(), null, empresa);
        publicar(v);
        candidato(v);

        for (List<String> ordem : List.of(comp, comp.reversed())) {
            em.flush();
            em.clear();
            modelos.atualizar(m.id(), new PlanoModeloRequest("Ordem", "Outra descrição " + ordem.get(0), "Engenharia",
                    "presencial", "Objetivo.", List.of("Aprender"), List.of(), ordem,
                    List.of(new PlanoModeloRequest.Fase("f1", "Integração", null)), List.of(item("API REST", 20, "Passos")),
                    null), empresa);
        }

        assertThat(avisos()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from vaga_alteracao where vaga_id = ?", Long.class, v)).isZero();
    }
}
